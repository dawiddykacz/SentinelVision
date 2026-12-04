package pk.computer.vision.backend.services;

import org.springframework.stereotype.Service;
import java.time.LocalDateTime;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class CooldownService {
    private final ConcurrentHashMap<String, LocalDateTime> cooldowns = new ConcurrentHashMap<>();

    public void applyCooldown(String cameraId, int minutes) {
        cooldowns.put(cameraId, LocalDateTime.now().plusMinutes(minutes));
    }

    public boolean isMuted(String cameraId) {
        LocalDateTime expiry = cooldowns.get(cameraId);
        if (expiry == null) return false;

        if (LocalDateTime.now().isAfter(expiry)) {
            cooldowns.remove(cameraId);
            return false;
        }
        return true;
    }
}