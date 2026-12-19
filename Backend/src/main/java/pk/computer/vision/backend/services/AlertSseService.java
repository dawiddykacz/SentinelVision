package pk.computer.vision.backend.services;

import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

@Service
public class AlertSseService {
    private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();

    public SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(0L);
        emitters.add(emitter);
        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> {
            emitter.complete();
            emitters.remove(emitter);
        });
        emitter.onError(e -> emitters.remove(emitter));
        try {
            emitter.send(SseEmitter.event().name("connected").data("ok"));
        } catch (IOException e) {
            emitters.remove(emitter);
        }
        return emitter;
    }

    public void broadcastNewAlert(String cameraId, String eventType) {
        if (emitters.isEmpty()) {
            return;
        }
        String payload = String.format("{\"cameraId\":\"%s\",\"eventType\":\"%s\"}", cameraId, eventType);
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event().name("new-alert").data(payload));
            } catch (Exception e) {
                emitters.remove(emitter);
            }
        }
    }
}
