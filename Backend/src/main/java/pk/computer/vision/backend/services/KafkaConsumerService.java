package pk.computer.vision.backend.services;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import pk.computer.vision.backend.models.AnomalyEvent;
import pk.computer.vision.backend.repositories.AnomalyEventRepository;

import java.time.LocalDateTime;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class KafkaConsumerService {

    @Autowired
    private AnomalyEventRepository eventRepository;

    @Autowired
    private EmailService emailService;

    @Autowired
    private LocationService locationService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    private CooldownService cooldownService;

    @Autowired(required = false)
    private AlertSseService alertSseService;

    private final ConcurrentHashMap<String, LocalDateTime> throttleMap = new ConcurrentHashMap<>();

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
                String eventType = alert.path("type").asText();
                String throttleKey = cameraId + "-" + eventType;

                LocalDateTime lastTime = throttleMap.get(throttleKey);
                if (lastTime != null && LocalDateTime.now().isBefore(lastTime.plusSeconds(30))) {
                    continue;
                }
                throttleMap.put(throttleKey, LocalDateTime.now());

                AnomalyEvent event = new AnomalyEvent();
                event.setCameraId(cameraId);
                event.setEventType(eventType);
                if (alert.hasNonNull("item")) {
                    event.setItemType(alert.path("item").asText());
                }
                event.setConfidence(alert.path("confidence").asDouble(1.0));
                event.setTimestamp(LocalDateTime.now());
                event.setStatus("NEW");
                event.setFrameData(frameData);

                var currentLocation = locationService.getLocation(cameraId);
                if (currentLocation != null) {
                    event.setLatitude(currentLocation.getLatitude());
                    event.setLongitude(currentLocation.getLongitude());
                }

                eventRepository.save(event);
                if (alertSseService != null) {
                    alertSseService.broadcastNewAlert(cameraId, eventType);
                }
                emailService.sendAlertEmail(event.getEventType(), cameraId, event.getConfidence());
            }
        } catch (Exception e) {
            System.err.println("Błąd z Kafki: " + e.getMessage());
        }
    }
}