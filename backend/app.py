import os
import cv2
import numpy as np
from flask import Flask, request, jsonify
from flask_cors import CORS
from PIL import Image
from transformers import pipeline
import io
import base64
import tempfile
import threading
import time

app = Flask(__name__)
CORS(app)

CANDIDATE_LABELS = ["fog", "smoke", "clear weather", "fire"]

print("Loading model... this may take a moment.")
try:
    classifier = pipeline("zero-shot-image-classification", model="openai/clip-vit-base-patch32")
    print("Model loaded successfully.")
except Exception as e:
    print(f"Error loading model: {e}")
    classifier = None

def classify_image(pil_image):
    results = classifier(pil_image, candidate_labels=CANDIDATE_LABELS)
    top = results[0]
    return {
        'label': top['label'],
        'score': float(top['score']),
        'all_results': [{'label': r['label'], 'score': float(r['score'])} for r in results]
    }

def classify_cv2_frame(frame):
    rgb = cv2.cvtColor(frame, cv2.COLOR_BGR2RGB)
    pil_img = Image.fromarray(rgb)
    return classify_image(pil_img)

def get_heatmap(frame, target_label, grid=3):
    """Divide frame into grid x grid cells and return per-cell scores for target_label."""
    h, w = frame.shape[:2]
    ch, cw = h // grid, w // grid
    heatmap = []
    for row in range(grid):
        for col in range(grid):
            y1, y2 = row * ch, (row + 1) * ch
            x1, x2 = col * cw, (col + 1) * cw
            cell = frame[y1:y2, x1:x2]
            rgb_cell = cv2.cvtColor(cell, cv2.COLOR_BGR2RGB)
            pil_cell = Image.fromarray(rgb_cell)
            results = classifier(pil_cell, candidate_labels=CANDIDATE_LABELS)
            score = next((r['score'] for r in results if r['label'] == target_label), 0.0)
            heatmap.append(float(score))
    return heatmap  # list of grid*grid floats

@app.route('/ping', methods=['GET'])
def ping():
    return jsonify({'status': 'ok'})

# ─── Live Webcam State ──────────────────────────────────────────────
live_cap = None
live_thread = None
live_running = False
live_lock = threading.Lock()
latest_b64 = None
latest_result = {'label': 'idle', 'score': 0.0}

def live_webcam_worker():
    global live_cap, latest_b64, latest_result, live_running
    live_cap = cv2.VideoCapture(0)
    frame_idx = 0
    while live_running:
        ret, frame = live_cap.read()
        if not ret:
            time.sleep(0.05)
            continue
        
        # Classify every 10 frames (~3 fps for AI) to keep it lightweight
        if frame_idx % 10 == 0:
            res = classify_cv2_frame(frame)
            with live_lock:
                latest_result = res
        
        # Resize slightly to make streaming very fast
        frame_resized = cv2.resize(frame, (640, 480))
        _, buf = cv2.imencode('.jpg', frame_resized, [cv2.IMWRITE_JPEG_QUALITY, 70])
        b64 = base64.b64encode(buf).decode('utf-8')
        
        with live_lock:
            latest_b64 = b64
            
        frame_idx += 1
        time.sleep(0.03) # ~30 fps cap
        
    live_cap.release()
    live_cap = None

@app.route('/webcam_start', methods=['POST'])
def webcam_start():
    global live_running, live_thread
    if classifier is None:
        return jsonify({'error': 'Model not loaded'}), 500
    with live_lock:
        if not live_running:
            live_running = True
            live_thread = threading.Thread(target=live_webcam_worker, daemon=True)
            live_thread.start()
    return jsonify({'status': 'started'})

@app.route('/webcam_stop', methods=['POST'])
def webcam_stop():
    global live_running
    live_running = False
    return jsonify({'status': 'stopped'})

@app.route('/webcam_live_frame', methods=['GET'])
def webcam_live_frame():
    with live_lock:
        if latest_b64 is None:
            return jsonify({'status': 'waiting'})
        return jsonify({
            'status': 'ok',
            'snapshot': latest_b64,
            'label': latest_result['label'],
            'score': latest_result['score'],
            'all_results': latest_result.get('all_results', [])
        })
# ────────────────────────────────────────────────────────────────────

@app.route('/predict_image', methods=['POST'])
def predict_image():
    if classifier is None: return jsonify({'error': 'Model not loaded'}), 500
    if 'image' not in request.files: return jsonify({'error': 'No image file provided'}), 400
    file = request.files['image']
    try:
        image = Image.open(file).convert("RGB")
        return jsonify(classify_image(image))
    except Exception as e:
        return jsonify({'error': str(e)}), 500

@app.route('/predict_video', methods=['POST'])
def predict_video():
    if classifier is None: return jsonify({'error': 'Model not loaded'}), 500
    if 'video' not in request.files: return jsonify({'error': 'No video file provided'}), 400
    file = request.files['video']
    suffix = os.path.splitext(file.filename)[1] or '.mp4'
    try:
        with tempfile.NamedTemporaryFile(suffix=suffix, delete=False) as tmp:
            file.save(tmp.name)
            tmp_path = tmp.name
        cap = cv2.VideoCapture(tmp_path)
        if not cap.isOpened(): return jsonify({'error': 'Cannot open video file'}), 500
        total_frames = int(cap.get(cv2.CAP_PROP_FRAME_COUNT))
        fps = cap.get(cv2.CAP_PROP_FPS) or 25
        sample_interval = max(1, int(fps))
        max_samples = 10
        label_scores = {}
        frames_processed = 0
        frame_snapshots = []
        frame_num = 0
        while frames_processed < max_samples:
            cap.set(cv2.CAP_PROP_POS_FRAMES, frame_num)
            ret, frame = cap.read()
            if not ret: break
            result = classify_cv2_frame(frame)
            lbl = result['label']
            label_scores[lbl] = label_scores.get(lbl, 0) + result['score']
            _, buf = cv2.imencode('.jpg', cv2.resize(frame, (320, 240)))
            frame_snapshots.append({
                'frame': frame_num, 'label': lbl, 'score': result['score'],
                'thumbnail': base64.b64encode(buf).decode('utf-8')
            })
            frame_num += sample_interval
            frames_processed += 1
        cap.release()
        os.unlink(tmp_path)
        if not label_scores: return jsonify({'error': 'No frames could be processed'}), 500
        top_label = max(label_scores, key=label_scores.get)
        top_score = label_scores[top_label] / frames_processed

        # Run heatmap on the frame with the highest score for the top label
        best_snapshot = max(frame_snapshots, key=lambda s: s['score'] if s['label'] == top_label else 0)
        heatmap_label = top_label if top_label != 'fire' else 'smoke'
        hm_target = top_label  # use raw label for CLIP query

        # Re-open video to get best frame for heatmap
        heatmap = []
        try:
            cap2 = cv2.VideoCapture(tmp_path if os.path.exists(tmp_path) else '')
        except:
            cap2 = None

        # Rebuild best frame from thumbnail instead (faster)
        try:
            thumb_bytes = base64.b64decode(best_snapshot['thumbnail'])
            np_arr = np.frombuffer(thumb_bytes, np.uint8)
            best_frame = cv2.imdecode(np_arr, cv2.IMREAD_COLOR)
            heatmap = get_heatmap(best_frame, hm_target, grid=3)
        except Exception as he:
            print(f"Heatmap error: {he}")
            heatmap = [0.0] * 9

        return jsonify({
            'label': top_label, 'score': float(top_score),
            'frames_analyzed': frames_processed,
            'snapshots': frame_snapshots,
            'heatmap': heatmap,
            'heatmap_label': hm_target
        })
    except Exception as e:
        return jsonify({'error': str(e)}), 500

@app.route('/predict_webcam', methods=['POST'])
def predict_webcam():
    return jsonify({'error': 'Use live endpoints'})

@app.route('/predict_cctv', methods=['POST'])
def predict_cctv():
    if classifier is None: return jsonify({'error': 'Model not loaded'}), 500
    data = request.get_json()
    if not data or 'url' not in data: return jsonify({'error': 'No stream URL provided'}), 400
    stream_url = data['url']
    try:
        cap = cv2.VideoCapture(stream_url)
        if not cap.isOpened(): return jsonify({'error': f'Cannot open stream: {stream_url}'}), 500
        for _ in range(5): cap.read()
        ret, frame = cap.read()
        cap.release()
        if not ret: return jsonify({'error': 'Failed to read frame from stream'}), 500
        result = classify_cv2_frame(frame)
        _, buf = cv2.imencode('.jpg', frame)
        result['snapshot'] = base64.b64encode(buf).decode('utf-8')
        return jsonify(result)
    except Exception as e:
        return jsonify({'error': str(e)}), 500

if __name__ == '__main__':
    app.run(host='0.0.0.0', port=5001, debug=False)
