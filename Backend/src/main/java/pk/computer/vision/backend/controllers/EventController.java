package pk.computer.vision.backend.controllers;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import pk.computer.vision.backend.models.AnomalyEvent;
import pk.computer.vision.backend.repositories.AnomalyEventRepository;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/events")
@CrossOrigin(origins = "*")
public class EventController {

    @Autowired
    private AnomalyEventRepository repository;

    // Pobieranie wszystkich zdarzeń
    @GetMapping
    public List<AnomalyEvent> getAllEvents() {
        return repository.findAll();
    }

    // Aktualizacja statusu (Akceptuj/Odrzuć)
    @PutMapping("/{id}/status")
    public ResponseEntity<?> updateStatus(@PathVariable Long id, @RequestParam String status) {
        return repository.findById(id).map(event -> {
            event.setStatus(status);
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