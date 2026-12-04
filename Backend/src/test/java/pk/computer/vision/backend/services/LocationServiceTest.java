package pk.computer.vision.backend.services;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pk.computer.vision.backend.controllers.LocationController.PatrolLocation;

import java.util.Collection;

import static org.junit.jupiter.api.Assertions.*;

public class LocationServiceTest {

    private LocationService locationService;

    @BeforeEach
    void setUp() {
        locationService = new LocationService();
    }

    @Test
    void addLocation_ShouldStoreLocation() {
        PatrolLocation location = new PatrolLocation();
        location.setPatrolId("cam-01");
        location.setLatitude(50.0);
        location.setLongitude(20.0);

        locationService.addLocation("cam-01", location);

        PatrolLocation retrieved = locationService.getLocation("cam-01");
        assertNotNull(retrieved);
        assertEquals("cam-01", retrieved.getPatrolId());
        assertEquals(50.0, retrieved.getLatitude());
        assertEquals(20.0, retrieved.getLongitude());
    }

    @Test
    void getLocation_WhenNotExists_ShouldReturnNull() {
        PatrolLocation retrieved = locationService.getLocation("unknown-cam");

        assertNull(retrieved);
    }

    @Test
    void getValues_ShouldReturnAllStoredLocations() {
        PatrolLocation loc1 = new PatrolLocation();
        loc1.setPatrolId("cam-01");

        PatrolLocation loc2 = new PatrolLocation();
        loc2.setPatrolId("cam-02");

        locationService.addLocation("cam-01", loc1);
        locationService.addLocation("cam-02", loc2);

        Collection<PatrolLocation> values = locationService.getValues();

        assertNotNull(values);
        assertEquals(2, values.size());
        assertTrue(values.contains(loc1));
        assertTrue(values.contains(loc2));
    }

    @Test
    void addLocation_WhenSameIdExists_ShouldOverwriteLocation() {
        PatrolLocation loc1 = new PatrolLocation();
        loc1.setPatrolId("cam-01");
        loc1.setLatitude(10.0);

        PatrolLocation loc2 = new PatrolLocation();
        loc2.setPatrolId("cam-01");
        loc2.setLatitude(20.0);

        locationService.addLocation("cam-01", loc1);
        locationService.addLocation("cam-01", loc2);

        PatrolLocation retrieved = locationService.getLocation("cam-01");
        assertNotNull(retrieved);
        assertEquals(20.0, retrieved.getLatitude());
        assertEquals(1, locationService.getValues().size());
    }
}