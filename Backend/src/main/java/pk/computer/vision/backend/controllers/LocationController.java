package pk.computer.vision.backend.controllers;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.concurrent.ConcurrentHashMap;

@RestController
@RequestMapping("/api/location")
@CrossOrigin(origins = "*")
public class LocationController {

    private final ConcurrentHashMap<String, PatrolLocation> latestLocations = new ConcurrentHashMap<>();

    @PostMapping("/update")
    public ResponseEntity<String> updateLocation(@RequestBody PatrolLocation location) {
        location.setTimestamp(LocalDateTime.now());
        latestLocations.put(location.getPatrolId(), location);
        return ResponseEntity.ok("Zaktualizowano lokalizację");
    }

    @GetMapping("/latest")
    public ResponseEntity<Collection<PatrolLocation>> getLatestLocations() {
        return ResponseEntity.ok(latestLocations.values());
    }

    public PatrolLocation getLocationForPatrol(String patrolId) {
        return latestLocations.get(patrolId);
    }

    public static class PatrolLocation {
        private String patrolId;
        private double latitude;
        private double longitude;
        private LocalDateTime timestamp;

        public String getPatrolId() {
            return patrolId;
        }

        public void setPatrolId(String patrolId) {
            this.patrolId = patrolId;
        }

        public double getLatitude() {
            return latitude;
        }

        public void setLatitude(double latitude) {
            this.latitude = latitude;
        }

        public double getLongitude() {
            return longitude;
        }

        public void setLongitude(double longitude) {
            this.longitude = longitude;
        }

        public LocalDateTime getTimestamp() {
            return timestamp;
        }

        public void setTimestamp(LocalDateTime timestamp) {
            this.timestamp = timestamp;
        }
    }
}