import base64
import logging
import os
import tempfile
import threading
import time
import warnings
import cv2
from flask import Flask, jsonify, request
from flask_cors import CORS
import numpy as np
from PIL import Image
from transformers import pipeline

# Suppress noisy warnings
warnings.filterwarnings("ignore")
os.environ["HF_HUB_DISABLE_IMPLICIT_TOKEN"] = "1"
logging.getLogger("werkzeug").setLevel(logging.ERROR)

app = Flask(__name__)
CORS(app)

CANDIDATE_LABELS = ["fog", "smoke", "clear weather", "fire"]

print("Loading classification model... this may take a moment.")
try:
    classifier = pipeline("zero-shot-image-classification", model="openai/clip-vit-base-patch32")
    print("Model loaded successfully.")
except Exception as err:
    print(f"Error loading model: {err}")
    classifier = None


def classify_image(pil_image):
    results = classifier(pil_image, candidate_labels=CANDIDATE_LABELS)
    top_result = results[0]
    return {
        'label': top_result['label'],
        'score': float(top_result['score']),
        'all_results': [
            {'label': r['label'], 'score': float(r['score'])}
            for r in results
        ]
    }


def classify_cv2_frame(frame):
    rgb_frame = cv2.cvtColor(frame, cv2.COLOR_BGR2RGB)
    pil_img = Image.fromarray(rgb_frame)
    return classify_image(pil_img)


def get_heatmap(frame, target_label, grid=3):
    height, width = frame.shape[:2]
    cell_height, cell_width = height // grid, width // grid
    heatmap = []
    
    for row in range(grid):
        for col in range(grid):
            y1 = row * cell_height
            y2 = (row + 1) * cell_height
            x1 = col * cell_width
            x2 = (col + 1) * cell_width
            
            cell = frame[y1:y2, x1:x2]
            rgb_cell = cv2.cvtColor(cell, cv2.COLOR_BGR2RGB)
            pil_cell = Image.fromarray(rgb_cell)
            
            results = classifier(pil_cell, candidate_labels=CANDIDATE_LABELS)
            score = next((r['score'] for r in results if r['label'] == target_label), 0.0)
            heatmap.append(float(score))
            
    return heatmap


@app.route('/ping', methods=['GET'])
def ping():
    return jsonify({'status': 'ok'})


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
        
        if frame_idx % 10 == 0:
            res = classify_cv2_frame(frame)
            with live_lock:
                latest_result = res
        
        frame_resized = cv2.resize(frame, (640, 480))
        _, buffer = cv2.imencode('.jpg', frame_resized, [cv2.IMWRITE_JPEG_QUALITY, 70])
        b64_data = base64.b64encode(buffer).decode('utf-8')
        
        with live_lock:
            latest_b64 = b64_data
            
        frame_idx += 1
        time.sleep(0.03) 
        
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


@app.route('/predict_image', methods=['POST'])
def predict_image():
    if classifier is None:
        return jsonify({'error': 'Model not loaded'}), 500
        
    if 'image' not in request.files:
        return jsonify({'error': 'No image file provided'}), 400
        
    file = request.files['image']
    try:
        image = Image.open(file).convert("RGB")
        res = classify_image(image)
        print("PREDICTION RESULT:", res)
        return jsonify(res)
    except Exception as err:
        print("PREDICTION ERROR:", err)
        return jsonify({'error': str(err)}), 500


@app.route('/predict_video', methods=['POST'])
def predict_video():
    if classifier is None:
        return jsonify({'error': 'Model not loaded'}), 500
        
    if 'video' not in request.files:
        return jsonify({'error': 'No video file provided'}), 400
        
    file = request.files['video']
    file_suffix = os.path.splitext(file.filename)[1] or '.mp4'
    
    try:
        with tempfile.NamedTemporaryFile(suffix=file_suffix, delete=False) as tmp_file:
            file.save(tmp_file.name)
            tmp_path = tmp_file.name
            
        capture = cv2.VideoCapture(tmp_path)
        if not capture.isOpened():
            return jsonify({'error': 'Cannot open video file'}), 500
            
        fps = capture.get(cv2.CAP_PROP_FPS) or 25
        sample_interval = max(1, int(fps))
        max_samples = 10
        
        label_scores = {}
        frames_processed = 0
        frame_snapshots = []
        frame_num = 0
        
        while frames_processed < max_samples:
            capture.set(cv2.CAP_PROP_POS_FRAMES, frame_num)
            ret, frame = capture.read()
            if not ret:
                break
                
            result = classify_cv2_frame(frame)
            label = result['label']
            
            label_scores[label] = label_scores.get(label, 0.0) + result['score']
            
            _, buffer = cv2.imencode('.jpg', cv2.resize(frame, (320, 240)))
            frame_snapshots.append({
                'frame': frame_num,
                'label': label,
                'score': result['score'],
                'thumbnail': base64.b64encode(buffer).decode('utf-8')
            })
            
            frame_num += sample_interval
            frames_processed += 1
            
        capture.release()
        
        try:
            os.unlink(tmp_path)
        except Exception:
            pass
            
        if not label_scores:
            return jsonify({'error': 'No frames could be processed'}), 500
            
        top_label = max(label_scores, key=label_scores.get)
        top_score = label_scores[top_label] / frames_processed

        best_snapshot = max(frame_snapshots, key=lambda s: s['score'] if s['label'] == top_label else 0.0)
        heatmap_label_target = top_label
        
        heatmap = []
        try:
            thumbnail_bytes = base64.b64decode(best_snapshot['thumbnail'])
            np_array = np.frombuffer(thumbnail_bytes, np.uint8)
            best_frame = cv2.imdecode(np_array, cv2.IMREAD_COLOR)
            heatmap = get_heatmap(best_frame, heatmap_label_target, grid=3)
        except Exception as heatmap_err:
            print(f"Heatmap generation error: {heatmap_err}")
            heatmap = [0.0] * 9

        return jsonify({
            'label': top_label,
            'score': float(top_score),
            'frames_analyzed': frames_processed,
            'snapshots': frame_snapshots,
            'heatmap': heatmap,
            'heatmap_label': heatmap_label_target
        })
        
    except Exception as err:
        return jsonify({'error': str(err)}), 500


@app.route('/predict_cctv', methods=['POST'])
def predict_cctv():
    if classifier is None:
        return jsonify({'error': 'Model not loaded'}), 500
        
    data = request.get_json()
    if not data or 'url' not in data:
        return jsonify({'error': 'No stream URL provided'}), 400
        
    stream_url = data['url']
    try:
        capture = cv2.VideoCapture(stream_url)
        if not capture.isOpened():
            return jsonify({'error': f'Cannot open stream: {stream_url}'}), 500
            
        for _ in range(5):
            capture.read()
            
        ret, frame = capture.read()
        capture.release()
        
        if not ret:
            return jsonify({'error': 'Failed to read frame from stream'}), 500
            
        result = classify_cv2_frame(frame)
        _, buffer = cv2.imencode('.jpg', frame)
        result['snapshot'] = base64.b64encode(buffer).decode('utf-8')
        
        return jsonify(result)
    except Exception as err:
        return jsonify({'error': str(err)}), 500


if __name__ == '__main__':
    app.run(host='0.0.0.0', port=5001, debug=False)
