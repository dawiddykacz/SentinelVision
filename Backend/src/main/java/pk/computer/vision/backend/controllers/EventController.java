package pk.computer.vision.backend.controllers;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import pk.computer.vision.backend.models.SecurityEvent;
import pk.computer.vision.backend.repositories.EventRepository;
import pk.computer.vision.backend.services.CooldownService;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/events")
@CrossOrigin(origins = "*")
public class EventController {

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private CooldownService cooldownService;

    @GetMapping
    public List<SecurityEvent> getAllEvents() {
        return eventRepository.findAllByOrderByTimestampDesc();
    }

    @PutMapping("/{id}/status")
    public ResponseEntity<SecurityEvent> updateStatus(@PathVariable Long id, @RequestParam String status) {
        return eventRepository.findById(id).map(event -> {
            event.setStatus(status.toUpperCase());

            if ("ACCEPTED".equalsIgnoreCase(status)) {
                cooldownService.applyCooldown(event.getCameraId(), 5);
            }

            return ResponseEntity.ok(eventRepository.save(event));
        }).orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/hotspots")
    public List<?> getHotspots() {
        return eventRepository.getHotspots().stream()
                .map(obj -> Map.of("cameraId", obj[0], "count", obj[1]))
                .collect(Collectors.toList());
    }
}