package pk.computer.vision.backend.controllers;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

@RestController
@RequestMapping("/api/camera")
@CrossOrigin(origins = "*")
public class VideoController {
    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    static final String UPLOAD_DIR = "uploads/videos/";
    private static final long ACTIVE_CAMERA_TTL_MS = 20_000L;
    private static final long RAW_VIDEO_RETENTION_MS = 120_000L;

    private final List<SseEmitter> streamEmitters = new CopyOnWriteArrayList<>();

    @GetMapping("/hello")
    public ResponseEntity<String> registerSession() {
        String sessionId = UUID.randomUUID().toString();
        return ResponseEntity.ok(sessionId);
    }

    @GetMapping(value = "/stream-events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter subscribeToVideoChunks() {
        SseEmitter emitter = new SseEmitter(0L);
        streamEmitters.add(emitter);
        emitter.onCompletion(() -> streamEmitters.remove(emitter));
        emitter.onTimeout(() -> {
            emitter.complete();
            streamEmitters.remove(emitter);
        });
        emitter.onError(e -> streamEmitters.remove(emitter));
        try {
            emitter.send(SseEmitter.event().name("connected").data("ok"));
        } catch (IOException e) {
            streamEmitters.remove(emitter);
        }
        return emitter;
    }

    @PostMapping("/upload/{sessionId}")
    public ResponseEntity<String> uploadVideo(
            @PathVariable("sessionId") String sessionId,
            @RequestParam("file") MultipartFile file) {

        if (file.isEmpty()) {
            return ResponseEntity.badRequest().body("Brak pliku w żądaniu.");
        }

        try {
            Path dirPath = Paths.get(UPLOAD_DIR);
            Files.createDirectories(dirPath);

            long uploadedAt = System.currentTimeMillis();
            String safeSessionId = sessionId.replaceAll("[^a-zA-Z0-9\\-]", "");
            String fileName = safeSessionId + "_" + uploadedAt + ".mp4";
            Path filePath = dirPath.resolve(fileName);

            Files.copy(file.getInputStream(), filePath, StandardCopyOption.REPLACE_EXISTING);

            broadcastNewChunk(safeSessionId, fileName);

            String jsonMessage = String.format(
                    "{\"session_id\":\"%s\", \"file_path\":\"%s\", \"uploaded_at\":%d}",
                    safeSessionId,
                    filePath.toAbsolutePath().toString().replace("\\", "/"),
                    uploadedAt
            );
            kafkaTemplate.send("video_uploads", jsonMessage);

            return ResponseEntity.ok("Plik przesłany. Sesja: " + safeSessionId);
        } catch (IOException e) {
            e.printStackTrace();
            return ResponseEntity.internalServerError().body("Błąd zapisu na serwerze.");
        }
    }

    private void broadcastNewChunk(String sessionId, String fileName) {
        if (streamEmitters.isEmpty()) {
            return;
        }
        String payload = String.format("{\"sessionId\":\"%s\",\"fileName\":\"%s\"}", sessionId, fileName);
        for (SseEmitter emitter : streamEmitters) {
            try {
                emitter.send(SseEmitter.event().name("chunk").data(payload));
            } catch (Exception e) {
                streamEmitters.remove(emitter);
            }
        }
    }

    @GetMapping("/active-cameras")
    public ResponseEntity<Map<String, String>> getActiveCameras() {
        File dir = new File(UPLOAD_DIR);
        File[] files = dir.listFiles((d, name) -> name.endsWith(".mp4") && !name.endsWith("_alert.mp4"));

        Map<String, String> activeCameras = new HashMap<>();

        if (files == null || files.length == 0) {
            return ResponseEntity.ok(activeCameras);
        }

        Map<String, File> latestFilesPerSession = new HashMap<>();

        for (File f : files) {
            String[] parts = f.getName().split("_");
            if (parts.length >= 2) {
                String sessionId = parts[0];
                if (!latestFilesPerSession.containsKey(sessionId) ||
                        f.lastModified() > latestFilesPerSession.get(sessionId).lastModified()) {
                    latestFilesPerSession.put(sessionId, f);
                }
            }
        }

        long currentTime = System.currentTimeMillis();
        for (Map.Entry<String, File> entry : latestFilesPerSession.entrySet()) {
            if (currentTime - entry.getValue().lastModified() < ACTIVE_CAMERA_TTL_MS) {
                activeCameras.put(entry.getKey(), entry.getValue().getName());
            }
        }

        return ResponseEntity.ok(activeCameras);
    }

    @GetMapping("/latest")
    public ResponseEntity<String> getLatestVideo() {
        File dir = new File(UPLOAD_DIR);
        File[] files = dir.listFiles((d, name) -> name.endsWith(".mp4") && !name.endsWith("_alert.mp4"));

        if (files == null || files.length == 0) {
            return ResponseEntity.notFound().build();
        }

        File latestFile = files[0];
        for (File f : files) {
            if (f.lastModified() > latestFile.lastModified()) {
                latestFile = f;
            }
        }

        return ResponseEntity.ok(latestFile.getName());
    }

    @GetMapping(value = "/stream/{fileName}", produces = "video/mp4")
    public ResponseEntity<Resource> streamVideo(@PathVariable String fileName) {
        if (fileName.contains("..") || fileName.contains("/") || fileName.contains("\\")) {
            return ResponseEntity.badRequest().build();
        }
        Path baseDir = Paths.get(UPLOAD_DIR).toAbsolutePath().normalize();
        Path resolved = baseDir.resolve(fileName).normalize();
        if (!resolved.startsWith(baseDir)) {
            return ResponseEntity.badRequest().build();
        }
        File file = resolved.toFile();
        if (!file.exists()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(new FileSystemResource(file));
    }

    @Scheduled(fixedRate = 60_000L)
    public void cleanupOldRawVideos() {
        File dir = new File(UPLOAD_DIR);
        File[] files = dir.listFiles((d, name) -> name.endsWith(".mp4") && !name.endsWith("_alert.mp4"));
        if (files == null) {
            return;
        }
        long cutoff = System.currentTimeMillis() - RAW_VIDEO_RETENTION_MS;
        for (File f : files) {
            if (f.lastModified() < cutoff) {
                f.delete();
            }
        }
    }
}
