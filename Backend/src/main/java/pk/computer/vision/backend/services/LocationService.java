package pk.computer.vision.backend.services;

import org.springframework.stereotype.Service;
import pk.computer.vision.backend.controllers.LocationController;

import java.util.Collection;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class LocationService {

    private final ConcurrentHashMap<String, LocationController.PatrolLocation> latestLocations = new ConcurrentHashMap<>();

    public void addLocation(String id, LocationController.PatrolLocation location) {
        this.latestLocations.put(id, location);
    }

    public LocationController.PatrolLocation getLocation(String id) {
        return this.latestLocations.get(id);
    }

    public Collection<LocationController.PatrolLocation> getValues() {
        return latestLocations.values();
    }
}
