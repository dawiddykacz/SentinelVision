import cv2
import json
import base64
import math
import os
import time
from collections import defaultdict
from ultralytics import YOLO
from kafka import KafkaProducer, KafkaConsumer

try:
    import torch
    USE_CUDA = torch.cuda.is_available()
except Exception:
    USE_CUDA = False


def _load_model(pt_name, task):
    if USE_CUDA:
        print(f"Ładowanie modelu {pt_name} na GPU (CUDA, FP16).")
        return YOLO(pt_name)
    ov_dir = pt_name.replace('.pt', '_openvino_model')
    if os.path.isdir(ov_dir):
        print(f"Ładowanie zoptymalizowanego modelu OpenVINO: {ov_dir}")
        return YOLO(ov_dir, task=task)
    onnx_path = pt_name.replace('.pt', '.onnx')
    if os.path.isfile(onnx_path):
        print(f"Ładowanie zoptymalizowanego modelu ONNX: {onnx_path}")
        return YOLO(onnx_path, task=task)
    print(f"Ładowanie modelu PyTorch: {pt_name}")
    return YOLO(pt_name)


model_obj = _load_model('yolov8s.pt', task='detect')        # do broni i śledzenia tłumu
model_pose = _load_model('yolov8s-pose.pt', task='pose')    # YOLO-Pose do analizy szkieletu

KAFKA_URL = os.getenv('KAFKA_URL', 'kafka:9092')
TARGET_ANALYSIS_FPS = float(os.getenv('TARGET_ANALYSIS_FPS', '5.0'))
MAX_MESSAGE_AGE_SECONDS = float(os.getenv('MAX_MESSAGE_AGE_SECONDS', '15.0'))
ALERT_PREVIEW_MAX_WIDTH = 640

DANGEROUS_CLASSES = {43: "KNIFE", 34: "BASEBALL_BAT", 76: "SCISSORS"}
TARGET_CLASSES = [0, 34, 43, 76]

track_history = defaultdict(lambda: defaultdict(list))
HISTORY_LENGTH = 3
MAX_TRACKS_PER_CAMERA = 200
last_kafka_alert_time = defaultdict(float)
CROWD_THRESHOLD = 3


try:
    producer = KafkaProducer(
        bootstrap_servers=[KAFKA_URL],
        value_serializer=lambda v: json.dumps(v).encode('utf-8')
    )
    KAFKA_AVAILABLE = True
    print("Połączono z Kafką (Producent).")
except Exception as e:
    KAFKA_AVAILABLE = False
    print("Błąd producenta Kafka:", e)


def detect_fall_pose(keypoints):
    valid_pts = [pt for pt in keypoints if pt[0] > 0 and pt[1] > 0]
    if len(valid_pts) < 5:
        return False

    xs = [pt[0] for pt in valid_pts]
    ys = [pt[1] for pt in valid_pts]
    width = max(xs) - min(xs)
    height = max(ys) - min(ys)

    if height == 0:
        return False

    ratio = width / height

    head_pts = [pt for pt in [keypoints[0], keypoints[5], keypoints[6]] if pt[1] > 0]
    hip_pts = [pt for pt in [keypoints[11], keypoints[12]] if pt[1] > 0]

    if head_pts and hip_pts:
        head_y = sum([pt[1] for pt in head_pts]) / len(head_pts)
        hip_y = sum([pt[1] for pt in hip_pts]) / len(hip_pts)
        head_x = sum([pt[0] for pt in head_pts]) / len(head_pts)
        hip_x = sum([pt[0] for pt in hip_pts]) / len(hip_pts)

        dy = abs(head_y - hip_y)
        dx = abs(head_x - hip_x)

        if dy < dx:
            return True

        if head_y > (hip_y + 10):
            return True

    if ratio > 0.75:
        return True

    return False


def _encode_preview_jpeg(frame):
    frame_h, frame_w = frame.shape[:2]
    preview = frame
    if frame_w > ALERT_PREVIEW_MAX_WIDTH:
        scale = ALERT_PREVIEW_MAX_WIDTH / float(frame_w)
        preview = cv2.resize(frame, (ALERT_PREVIEW_MAX_WIDTH, max(1, int(frame_h * scale))))
    _, buffer = cv2.imencode('.jpg', preview, [int(cv2.IMWRITE_JPEG_QUALITY), 70])
    return base64.b64encode(buffer).decode('utf-8')


def process_frame(frame, camera_id="CAM_01", is_video=True):
    infer_kwargs = {"verbose": False}
    if USE_CUDA:
        infer_kwargs["half"] = True

    if is_video:
        results_obj = model_obj.track(
            frame,
            persist=True,
            tracker="bytetrack.yaml",
            classes=TARGET_CLASSES,
            conf=0.35,
            **infer_kwargs
        )
    else:
        results_obj = model_obj(
            frame,
            classes=TARGET_CLASSES,
            conf=0.35,
            **infer_kwargs
        )

    results_pose = model_pose(frame, conf=0.45, **infer_kwargs)

    alerts = []
    running_people_count = 0
    cam_tracks = track_history[camera_id]

    for result in results_obj:
        boxes = result.boxes
        if len(boxes) == 0:
            continue

        track_ids = boxes.id.int().cpu().tolist() if boxes.id is not None else [None] * len(boxes)

        for box, track_id in zip(boxes, track_ids):
            cls_id = int(box.cls[0])
            coords = box.xyxy[0].tolist()
            confidence = float(box.conf[0])

            if confidence < 0.35:
                continue

            if cls_id == 0:
                if track_id is not None:
                    x1, y1, x2, y2 = coords
                    cx, cy = (x1 + x2) / 2, (y1 + y2) / 2
                    person_height = y2 - y1

                    track = cam_tracks[track_id]
                    track.append((cx, cy))
                    if len(track) > HISTORY_LENGTH:
                        track.pop(0)
                    if len(track) == HISTORY_LENGTH:
                        distance = math.hypot(cx - track[0][0], cy - track[0][1])
                        if distance > max(12.0, person_height * 0.16):
                            running_people_count += 1

            elif cls_id in DANGEROUS_CLASSES:
                alerts.append({
                    "type": "DANGEROUS_ITEM",
                    "item": DANGEROUS_CLASSES[cls_id],
                    "confidence": confidence,
                    "coords": coords
                })

    if len(cam_tracks) > MAX_TRACKS_PER_CAMERA:
        oldest_keys = list(cam_tracks.keys())[:-MAX_TRACKS_PER_CAMERA // 2]
        for key in oldest_keys:
            del cam_tracks[key]

    if running_people_count >= CROWD_THRESHOLD:
        alerts.append({
            "type": "CROWD_RUNNING",
            "running_count": running_people_count,
            "confidence": 1.0,
            "coords": []
        })

    for result in results_pose:
        if result.keypoints is None:
            continue

        boxes_pose = result.boxes.xyxy.cpu().tolist()
        confs_pose = result.boxes.conf.cpu().tolist()
        keypoints_list = result.keypoints.xy.cpu().tolist()

        for box, conf, kpts in zip(boxes_pose, confs_pose, keypoints_list):
            if conf < 0.45:
                continue

            if detect_fall_pose(kpts):
                alerts.append({"type": "FALL_DETECTED", "confidence": conf, "coords": box})

    for alert in alerts:
        if alert.get("coords"):
            x1, y1, x2, y2 = map(int, alert["coords"])
            label = f"{alert['type']} ({alert['confidence']:.2f})"
            cv2.rectangle(frame, (x1, y1), (x2, y2), (0, 0, 255), 3)
            cv2.putText(frame, label, (x1, max(20, y1 - 10)), cv2.FONT_HERSHEY_SIMPLEX, 0.7, (0, 0, 255), 2)

    if alerts and KAFKA_AVAILABLE:
        current_time = time.time()

        if current_time - last_kafka_alert_time[camera_id] > 5.0:
            payload = {
                "camera_id": camera_id,
                "alerts": alerts,
                "frame_data": _encode_preview_jpeg(frame)
            }
            producer.send('security_events', payload)
            producer.flush(timeout=1)

            last_kafka_alert_time[camera_id] = current_time

    return alerts, frame


def process_video_file(file_path, session_id):
    started_at = time.time()
    print(f"Rozpoczęto analizę wideo: {file_path}")
    cap = cv2.VideoCapture(file_path)
    if not cap.isOpened():
        return

    raw_w = cap.get(cv2.CAP_PROP_FRAME_WIDTH)
    raw_h = cap.get(cv2.CAP_PROP_FRAME_HEIGHT)
    raw_fps = cap.get(cv2.CAP_PROP_FPS)

    frame_width = int(raw_w) if isinstance(raw_w, (int, float)) and raw_w > 0 else 0
    frame_height = int(raw_h) if isinstance(raw_h, (int, float)) and raw_h > 0 else 0
    fps = float(raw_fps) if isinstance(raw_fps, (int, float)) and raw_fps > 0 else 30.0

    frame_step = max(1, int(round(fps / TARGET_ANALYSIS_FPS))) if TARGET_ANALYSIS_FPS > 0 else 1
    out_fps = max(1.0, fps / frame_step)

    event_detected = False
    analyzed_frames = []
    frame_idx = 0

    while True:
        ret, frame = cap.read()
        if not ret:
            break

        if frame_idx % frame_step == 0:
            alerts, annotated_frame = process_frame(frame, camera_id=session_id, is_video=True)
            if alerts:
                event_detected = True
            analyzed_frames.append(annotated_frame)

        frame_idx += 1

    cap.release()

    if event_detected and analyzed_frames:
        out_path = file_path.replace(".mp4", "_alert.mp4")
        h, w = analyzed_frames[0].shape[:2]
        out_w = frame_width or w
        out_h = frame_height or h
        fourcc = cv2.VideoWriter_fourcc(*'mp4v')
        out = cv2.VideoWriter(out_path, fourcc, out_fps, (out_w, out_h))
        for f in analyzed_frames:
            out.write(f)
        out.release()
        print(f"Zapisano oznaczony film ze zdarzeniem: {out_path} ({len(analyzed_frames)} klatek w {time.time() - started_at:.2f}s)")
    else:
        print(f"Zakończono analizę bez zagrożeń: {file_path} ({len(analyzed_frames)}/{frame_idx} klatek w {time.time() - started_at:.2f}s)")


def is_message_stale(data, now_ms=None):
    uploaded_at = data.get('uploaded_at')
    if uploaded_at is None:
        return False
    if now_ms is None:
        now_ms = time.time() * 1000.0
    age_seconds = (now_ms - float(uploaded_at)) / 1000.0
    return age_seconds > MAX_MESSAGE_AGE_SECONDS


def start_kafka_consumer():
    if not KAFKA_AVAILABLE:
        print("Brak połączenia z Kafką. Analiza zatrzymana.")
        return

    consumer = KafkaConsumer(
        'video_uploads',
        bootstrap_servers=[KAFKA_URL],
        group_id='vision-analyzer-group',
        value_deserializer=lambda m: json.loads(m.decode('utf-8')),
        auto_offset_reset='latest'
    )
    print("Nasłuchiwanie na nowe filmy na topiku 'video_uploads'...")

    for message in consumer:
        data = message.value
        file_path = data.get('file_path')
        session_id = data.get('session_id')

        if is_message_stale(data):
            print(f"Pominięto przestarzały klip (> {MAX_MESSAGE_AGE_SECONDS}s): {file_path}")
            continue

        if file_path and os.path.exists(file_path):
            process_video_file(file_path, session_id)


if __name__ == "__main__":
    start_kafka_consumer()
