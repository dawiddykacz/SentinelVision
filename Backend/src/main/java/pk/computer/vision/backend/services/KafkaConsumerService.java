package pk.computer.vision.backend.services;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import pk.computer.vision.backend.models.AnomalyEvent;
import pk.computer.vision.backend.repositories.AnomalyEventRepository;
import java.time.LocalDateTime;

@Service
public class KafkaConsumerService {

    @Autowired
    private AnomalyEventRepository eventRepository;

    @Autowired
    private EmailService emailService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    private CooldownService cooldownService;

    @KafkaListener(topics = "security_events", groupId = "vision-backend-group")
    public void consumeSecurityEvents(String message) {
        try {
            JsonNode root = objectMapper.readTree(message);
            String cameraId = root.path("camera_id").asText();

            if (cooldownService.isMuted(cameraId)) {
                return;
            }

            String frameData = root.path("frame_data").asText();
            JsonNode alerts = root.path("alerts");

            for (JsonNode alert : alerts) {
                AnomalyEvent event = new AnomalyEvent();
                event.setCameraId(cameraId);
                event.setEventType(alert.path("type").asText());
                event.setConfidence(alert.path("confidence").asDouble(1.0));
                event.setTimestamp(LocalDateTime.now());
                event.setStatus("NEW");
                event.setFrameData(frameData);

                eventRepository.save(event);
                emailService.sendAlertEmail(event.getEventType(), cameraId, event.getConfidence());
            }
        } catch (Exception e) {
            System.err.println("Błąd z Kafki: " + e.getMessage());
        }
    }
}