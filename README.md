# AI-Powered Fog & Smoke Classification System

## Overview

This project is an AI-based desktop application that detects **Fog**, **Smoke**, or **Clear Weather** from images, videos, and CCTV/live camera streams.

The project has two main parts:

* **Java Frontend**: Provides the graphical dashboard.
* **Python Backend**: Handles AI prediction and video processing.

---

## Technologies Used

### Frontend

* Java
* Java Swing
* Graphics2D
* SwingWorker
* HttpURLConnection

### Backend

* Python
* Flask
* OpenCV
* Hugging Face Transformers
* OpenAI CLIP Model

---

## How It Works

```text
User uploads image/video
        ↓
Java sends file to Python Flask API
        ↓
Python processes the file using CLIP model
        ↓
Backend returns prediction result
        ↓
Java dashboard displays Fog/Smoke/Clear alert
```

---

## AI Model

This project uses:

```text
openai/clip-vit-base-patch32
```

CLIP is a zero-shot AI model that compares the image with labels like:

```text
clear weather
fog
smoke
```

It returns the best matching label with a confidence score.

---

## Setup

### Run Backend

```bash
cd backend
source venv/bin/activate
python3 app.py
```

Backend runs on:

```text
http://127.0.0.1:5001
```

### Run Frontend

Open a new terminal:

```bash
cd frontend
javac MainGUI.java
java MainGUI
```

---

## API Endpoints

```text
POST /predict_image
POST /predict_video
GET /health
```

---

## Example Output

```json
{
  "label": "smoke",
  "score": 0.89
}
```

---

## Why Flask?

Flask is used as a bridge between the Java frontend and Python AI backend. Java sends image/video files to Flask, and Flask returns the AI prediction result in JSON format.

---

## Future Enhancements

* Add YOLO for bounding box detection
* Add alarm or notification system
* Improve CCTV support
* Add detection history
* Train a custom model for better accuracy

---

## Author

**Himanshu Singh**

B.Tech CSE AIML

DIT University
