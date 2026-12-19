import numpy as np
from unittest.mock import patch, MagicMock
import sys

sys.modules['ultralytics'] = MagicMock()
sys.modules['kafka'] = MagicMock()

import detector


def test_detect_fall_pose_not_enough_points():
    kpts = [[10, 10], [20, 20]]
    assert detector.detect_fall_pose(kpts) is False


def test_detect_fall_pose_standing():
    kpts = [[0, 0]] * 17
    kpts[0] = [50, 10]
    kpts[11] = [45, 80]
    kpts[12] = [55, 80]

    assert detector.detect_fall_pose(kpts) is False


def test_detect_fall_pose_fallen_horizontally():
    kpts = [[0, 0]] * 17
    kpts[0] = [10, 50]  # Głowa
    kpts[5] = [20, 50]  # Ramię
    kpts[6] = [20, 55]  # Ramię
    kpts[11] = [100, 50]  # Biodro
    kpts[12] = [100, 55]  # Biodro
    kpts[15] = [180, 50]  # Kostka
    kpts[16] = [180, 55]  # Kostka

    assert detector.detect_fall_pose(kpts) is True


@patch('detector.KAFKA_AVAILABLE', True)
@patch('detector.producer')
@patch('detector.model_pose')
@patch('detector.model_obj')
def test_process_frame_dangerous_item(mock_model_obj, mock_model_pose, mock_producer):
    detector.last_kafka_alert_time.clear()
    frame = np.zeros((100, 100, 3), dtype=np.uint8)

    mock_box = MagicMock()
    mock_box.cls = [43]
    mock_box.conf = [0.85]

    xy_mock = MagicMock()
    xy_mock.tolist.return_value = [10, 10, 30, 30]
    mock_box.xyxy = [xy_mock]

    mock_boxes = MagicMock()
    mock_boxes.id = None
    mock_boxes.__len__.return_value = 1
    mock_boxes.__iter__.return_value = iter([mock_box])

    mock_result = MagicMock()
    mock_result.boxes = mock_boxes

    mock_model_obj.return_value = [mock_result]
    mock_model_pose.return_value = []

    alerts, annotated_frame = detector.process_frame(frame, is_video=False)

    assert len(alerts) == 1
    assert alerts[0]['type'] == 'DANGEROUS_ITEM'
    assert alerts[0]['item'] == 'KNIFE'
    assert alerts[0]['confidence'] == 0.85
    assert mock_producer.send.called


@patch('detector.KAFKA_AVAILABLE', True)
@patch('detector.producer')
@patch('detector.model_pose')
@patch('detector.model_obj')
def test_process_frame_fall_detected(
        mock_model_obj, mock_model_pose, mock_producer
):
    detector.last_kafka_alert_time.clear()
    frame = np.zeros((100, 100, 3), dtype=np.uint8)

    mock_model_obj.return_value = []

    kpts_data = [[0, 0] for _ in range(17)]
    kpts_data[0] = [10, 50]
    kpts_data[5] = [20, 50]
    kpts_data[6] = [20, 55]
    kpts_data[11] = [100, 50]
    kpts_data[12] = [100, 55]
    kpts_data[15] = [180, 50]
    kpts_data[16] = [180, 55]

    def tensor_mock(data):
        mock = MagicMock()
        mock.cpu.return_value = mock
        mock.tolist.return_value = data
        return mock

    mock_boxes = MagicMock()
    mock_boxes.xyxy = tensor_mock([[10, 50, 190, 70]])
    mock_boxes.conf = tensor_mock([0.9])

    mock_keypoints = MagicMock()
    mock_keypoints.xy = tensor_mock([kpts_data])

    mock_result = MagicMock()
    mock_result.boxes = mock_boxes
    mock_result.keypoints = mock_keypoints

    mock_model_pose.return_value = [mock_result]

    with patch('detector.detect_fall_pose', return_value=True):
        alerts, _ = detector.process_frame(
            frame,
            camera_id="CAM_FALL_TEST",
            is_video=False
        )

    assert len(alerts) == 1
    assert alerts[0]['type'] == 'FALL_DETECTED'
    assert alerts[0]['confidence'] == 0.9
    assert mock_producer.send.called


@patch('cv2.VideoWriter')
@patch('cv2.VideoCapture')
@patch('detector.process_frame')
def test_process_video_file_no_events_skips_writer(mock_process_frame, mock_vid_cap, mock_vid_writer):
    mock_cap_instance = MagicMock()
    mock_cap_instance.isOpened.return_value = True
    mock_cap_instance.get.return_value = 30.0
    mock_cap_instance.read.side_effect = [(True, np.zeros((10, 10, 3), dtype=np.uint8)), (False, None)]
    mock_vid_cap.return_value = mock_cap_instance

    mock_process_frame.return_value = ([], np.zeros((10, 10, 3), dtype=np.uint8))

    detector.process_video_file("test.mp4", "session_123")

    mock_vid_writer.assert_not_called()


@patch('cv2.VideoWriter')
@patch('cv2.VideoCapture')
@patch('detector.process_frame')
def test_process_video_file_with_events_writes_alert_video(mock_process_frame, mock_vid_cap, mock_vid_writer):
    mock_cap_instance = MagicMock()
    mock_cap_instance.isOpened.return_value = True
    mock_cap_instance.get.return_value = 30.0
    mock_cap_instance.read.side_effect = [(True, np.zeros((10, 10, 3), dtype=np.uint8)), (False, None)]
    mock_vid_cap.return_value = mock_cap_instance

    mock_process_frame.return_value = ([{"type": "DANGEROUS_ITEM"}], np.zeros((10, 10, 3), dtype=np.uint8))

    detector.process_video_file("test.mp4", "session_123")

    mock_vid_writer.assert_called_once()
    assert mock_vid_writer.call_args[0][0] == "test_alert.mp4"


@patch('cv2.VideoWriter')
@patch('cv2.VideoCapture')
@patch('detector.process_frame')
def test_process_video_file_skips_frames_by_target_fps(mock_process_frame, mock_vid_cap, mock_vid_writer):
    mock_cap_instance = MagicMock()
    mock_cap_instance.isOpened.return_value = True
    mock_cap_instance.get.return_value = 30.0  # 30 FPS / 5 TARGET_FPS -> step 6
    frames = [(True, np.zeros((10, 10, 3), dtype=np.uint8)) for _ in range(18)] + [(False, None)]
    mock_cap_instance.read.side_effect = frames
    mock_vid_cap.return_value = mock_cap_instance

    mock_process_frame.return_value = ([], np.zeros((10, 10, 3), dtype=np.uint8))

    detector.process_video_file("test.mp4", "session_123")

    # 18 frames with step 6 -> frames 0, 6, 12 = 3 analyzed frames
    assert mock_process_frame.call_count == 3


def test_is_message_stale():
    now_ms = 1_700_000_030_000.0
    assert detector.is_message_stale({"uploaded_at": now_ms - 5_000}, now_ms=now_ms) is False
    assert detector.is_message_stale({"uploaded_at": now_ms - 25_000}, now_ms=now_ms) is True
    assert detector.is_message_stale({}, now_ms=now_ms) is False
