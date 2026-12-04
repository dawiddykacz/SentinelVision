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
    kpts[0] = [10, 50]
    kpts[11] = [80, 50]
    kpts[12] = [80, 55]

    assert detector.detect_fall_pose(kpts) is True


@patch('detector.producer')
@patch('detector.model_pose')
@patch('detector.model_obj')
def test_process_frame_dangerous_item(mock_model_obj, mock_model_pose, mock_producer):
    frame = np.zeros((100, 100, 3), dtype=np.uint8)

    mock_box = MagicMock()
    mock_box.cls = [43]
    mock_box.conf = [0.85]
    mock_box.xyxy = [[10, 10, 30, 30]]
    mock_box.id = None

    mock_result = MagicMock()
    mock_result.boxes = [mock_box]
    mock_model_obj.return_value = [mock_result]
    mock_model_pose.return_value = []

    alerts, annotated_frame = detector.process_frame(frame, is_video=False)

    assert len(alerts) == 1
    assert alerts[0]['type'] == 'DANGEROUS_ITEM'
    assert alerts[0]['item'] == 'KNIFE'
    assert alerts[0]['confidence'] == 0.85
    assert mock_producer.send.called


@patch('detector.producer')
@patch('detector.model_pose')
@patch('detector.model_obj')
def test_process_frame_fall_detected(mock_model_obj, mock_model_pose, mock_producer):
    frame = np.zeros((100, 100, 3), dtype=np.uint8)

    mock_model_obj.return_value = []

    mock_pose_box = MagicMock()
    mock_pose_box.xyxy.cpu().tolist.return_value = [[10, 50, 90, 70]]
    mock_pose_box.conf.cpu().tolist.return_value = [0.9]

    mock_kpts = MagicMock()
    kpts_data = [[0, 0]] * 17
    kpts_data[0] = [10, 50]
    kpts_data[11] = [80, 50]
    mock_kpts.xy.cpu().tolist.return_value = [kpts_data]

    mock_pose_result = MagicMock()
    mock_pose_result.boxes = mock_pose_box
    mock_pose_result.keypoints = mock_kpts
    mock_model_pose.return_value = [mock_pose_result]

    alerts, _ = detector.process_frame(frame, is_video=False)

    assert len(alerts) == 1
    assert alerts[0]['type'] == 'FALL_DETECTED'
    assert mock_producer.send.called


@patch('os.remove')
@patch('cv2.VideoWriter')
@patch('cv2.VideoCapture')
@patch('detector.process_frame')
def test_process_video_file_no_events_deletes_file(mock_process_frame, mock_vid_cap, mock_vid_writer, mock_remove):
    mock_cap_instance = MagicMock()
    mock_cap_instance.isOpened.return_value = True
    mock_cap_instance.read.side_effect = [(True, np.zeros((10, 10, 3))), (False, None)]
    mock_vid_cap.return_value = mock_cap_instance

    mock_process_frame.return_value = ([], np.zeros((10, 10, 3)))

    detector.process_video_file("test.mp4", "session_123")

    mock_remove.assert_called_once_with("test_alert.mp4")


@patch('os.remove')
@patch('cv2.VideoWriter')
@patch('cv2.VideoCapture')
@patch('detector.process_frame')
def test_process_video_file_with_events_keeps_file(mock_process_frame, mock_vid_cap, mock_vid_writer, mock_remove):
    mock_cap_instance = MagicMock()
    mock_cap_instance.isOpened.return_value = True
    mock_cap_instance.read.side_effect = [(True, np.zeros((10, 10, 3))), (False, None)]
    mock_vid_cap.return_value = mock_cap_instance

    mock_process_frame.return_value = ([{"type": "DANGEROUS_ITEM"}], np.zeros((10, 10, 3)))

    detector.process_video_file("test.mp4", "session_123")

    mock_remove.assert_not_called()