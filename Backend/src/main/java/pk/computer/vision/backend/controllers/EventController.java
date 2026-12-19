package pk.computer.vision.backend.controllers;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import pk.computer.vision.backend.models.AnomalyEvent;
import pk.computer.vision.backend.repositories.AnomalyEventRepository;
import pk.computer.vision.backend.services.AlertSseService;
import pk.computer.vision.backend.services.CooldownService;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/events")
@CrossOrigin(origins = "*")
public class EventController {

    @Autowired
    private AnomalyEventRepository repository;

    @Autowired
    private CooldownService cooldownService;

    @Autowired(required = false)
    private AlertSseService alertSseService;

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamAlerts() {
        if (alertSseService == null) {
            return new SseEmitter(0L);
        }
        return alertSseService.subscribe();
    }

    @GetMapping
    public List<AnomalyEvent> getAllEvents(
            @RequestParam(required = false) String cameraId,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String eventType) {

        LocalDateTime fromDateTime = parseDateTime(from, false);
        LocalDateTime toDateTime = parseDateTime(to, true);

        return repository.findAll().stream()
                .filter(e -> cameraId == null || cameraId.isBlank()
                        || (e.getCameraId() != null && e.getCameraId().toLowerCase().contains(cameraId.trim().toLowerCase())))
                .filter(e -> status == null || status.isBlank()
                        || (e.getStatus() != null && e.getStatus().equalsIgnoreCase(status.trim())))
                .filter(e -> eventType == null || eventType.isBlank()
                        || (e.getEventType() != null && e.getEventType().equalsIgnoreCase(eventType.trim())))
                .filter(e -> fromDateTime == null
                        || (e.getTimestamp() != null && !e.getTimestamp().isBefore(fromDateTime)))
                .filter(e -> toDateTime == null
                        || (e.getTimestamp() != null && !e.getTimestamp().isAfter(toDateTime)))
                .collect(Collectors.toList());
    }

    private LocalDateTime parseDateTime(String raw, boolean endOfDay) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        try {
            return LocalDateTime.parse(trimmed);
        } catch (DateTimeParseException ignored) {
        }
        try {
            LocalDate date = LocalDate.parse(trimmed);
            return endOfDay ? date.atTime(LocalTime.MAX) : date.atStartOfDay();
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }

    @PutMapping("/{id}/status")
    public ResponseEntity<?> updateStatus(@PathVariable Long id, @RequestParam String status) {
        return repository.findById(id).map(event -> {
            event.setStatus(status.toUpperCase());

            if ("ACCEPTED".equalsIgnoreCase(status)) {
                cooldownService.applyCooldown(event.getCameraId(), 5);
            }

            repository.save(event);
            return ResponseEntity.ok().build();
        }).orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/hotspots")
    public List<?> getHotspots() {
        List<AnomalyEvent> accepted = repository.findAll().stream()
                .filter(e -> "ACCEPTED".equals(e.getStatus()))
                .collect(Collectors.toList());

        Map<String, Long> counts = accepted.stream()
                .collect(Collectors.groupingBy(AnomalyEvent::getCameraId, Collectors.counting()));

        return counts.entrySet().stream()
                .sorted((a, b) -> b.getValue().compareTo(a.getValue()))
                .map(e -> Map.of("cameraId", (Object) e.getKey(), "count", (Object) e.getValue()))
                .collect(Collectors.toList());
    }
}
