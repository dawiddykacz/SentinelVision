import React, { useState, useRef, useEffect } from 'react';
import { StyleSheet, Text, View, TouchableOpacity } from 'react-native';
import { CameraView, Camera } from 'expo-camera';
import * as FileSystem from 'expo-file-system/legacy';
import * as Location from 'expo-location';

export default function App() {
  const [hasPermission, setHasPermission] = useState<boolean | null>(false);
  const [isRecording, setIsRecording] = useState(false);
  const cameraRef = useRef<CameraView | null>(null);
  const isRecordingRef = useRef(false);
  const locationIntervalRef = useRef<ReturnType<typeof setInterval> | null>(null);

  // WPISZ TUTAJ IP SWOJEGO KOMPUTERA W SIECI WI-FI!
  const BASE_URL = 'http://192.168.1.101:8088';

  useEffect(() => {
    (async () => {
      const cameraStatus = await Camera.requestCameraPermissionsAsync();
      const audioStatus = await Camera.requestMicrophonePermissionsAsync();
      const locationStatus = await Location.requestForegroundPermissionsAsync();
      
      setHasPermission(
        cameraStatus.status === 'granted' && 
        audioStatus.status === 'granted' &&
        locationStatus.status === 'granted'
      );
    })();
  }, []);

  const startLocationTracking = (sessionId: string) => {
    locationIntervalRef.current = setInterval(async () => {
      try {
        let location = await Location.getCurrentPositionAsync({ accuracy: Location.Accuracy.Balanced });
        await fetch(`${BASE_URL}/api/location/update`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            patrolId: sessionId,
            latitude: location.coords.latitude,
            longitude: location.coords.longitude
          })
        });
      } catch (error) { console.warn('Błąd wysyłania GPS:', error); }
    }, 5000); 
  };

  const stopLocationTracking = () => {
    if (locationIntervalRef.current) clearInterval(locationIntervalRef.current);
  };

  const startRecordingLoop = async (sessionId: string) => {
    while (isRecordingRef.current) {
      try {
        const data = await cameraRef.current?.recordAsync({ maxDuration: 2 });
        if (data && data.uri) uploadVideo(data.uri, sessionId);
        await new Promise(resolve => setTimeout(resolve, 50));
      } catch (error) { await new Promise(resolve => setTimeout(resolve, 500)); }
    }
  };

  const handleRecord = async () => {
    if (isRecordingRef.current) {
      isRecordingRef.current = false;
      setIsRecording(false);
      stopLocationTracking();
      if (cameraRef.current) cameraRef.current.stopRecording();
    } else {
      isRecordingRef.current = true;
      setIsRecording(true);
      try {
        const response = await fetch(`${BASE_URL}/api/camera/hello`);
        const uuid = await response.text();
        startLocationTracking(uuid); 
        startRecordingLoop(uuid);
      } catch (error) {
        isRecordingRef.current = false;
        setIsRecording(false);
      }
    }
  };

  const uploadVideo = async (uri: any, sessionId: any) => {
    try {
      await FileSystem.uploadAsync(`${BASE_URL}/api/camera/upload/${sessionId}`, uri, {
        httpMethod: 'POST', uploadType: 1, fieldName: 'file', mimeType: 'video/mp4',
      });
    } catch (error) {
      console.error('Błąd wysyłania wideo:', error);
    } finally {
      try {
        await FileSystem.deleteAsync(uri, { idempotent: true });
      } catch (_) {}
    }
  };

  if (hasPermission === null) return <View style={styles.container}><Text>Oczekiwanie...</Text></View>;
  if (hasPermission === false) return <View style={styles.container}><Text>Brak dostępu.</Text></View>;

  return (
    <View style={styles.container}>
      <CameraView style={styles.camera} facing="back" mode="video" videoQuality="480p" mute={true} ref={cameraRef}>
        <View style={styles.buttonContainer}>
          <TouchableOpacity style={[styles.recordButton, isRecording && styles.recordingActive]} onPress={handleRecord}>
            <Text style={styles.text}>{isRecording ? 'Zatrzymaj nadawanie' : 'Nadawaj wideo'}</Text>
          </TouchableOpacity>
        </View>
      </CameraView>
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1 },
  camera: { flex: 1, justifyContent: 'flex-end', alignItems: 'center', paddingBottom: 40 },
  buttonContainer: { backgroundColor: 'transparent', marginBottom: 20 },
  recordButton: { backgroundColor: '#1976d2', paddingVertical: 15, paddingHorizontal: 30, borderRadius: 30 },
  recordingActive: { backgroundColor: '#d32f2f' },
  text: { fontSize: 18, color: 'white', fontWeight: 'bold' },
});