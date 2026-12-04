package pk.computer.vision.backend.controllers;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import pk.computer.vision.backend.services.LocationService;

import java.nio.charset.StandardCharsets;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
public class LocationControllerTest {

    private MockMvc mockMvc;

    @Mock
    private LocationService locationService;

    @InjectMocks
    private LocationController locationController;

    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(locationController)
                .defaultResponseCharacterEncoding(StandardCharsets.UTF_8)
                .build();
        objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
    }

    @Test
    void updateLocation_ShouldSaveLocationWithTimestamp() throws Exception {
        LocationController.PatrolLocation location = new LocationController.PatrolLocation();
        location.setPatrolId("patrol-01");
        location.setLatitude(50.0647);
        location.setLongitude(19.9450);

        mockMvc.perform(post("/api/location/update")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(location)))
                .andExpect(status().isOk())
                .andExpect(content().string("Zaktualizowano lokalizację"));

        ArgumentCaptor<LocationController.PatrolLocation> locationCaptor = ArgumentCaptor.forClass(LocationController.PatrolLocation.class);
        verify(locationService, times(1)).addLocation(eq("patrol-01"), locationCaptor.capture());

        LocationController.PatrolLocation savedLocation = locationCaptor.getValue();
        assertEquals("patrol-01", savedLocation.getPatrolId());
        assertEquals(50.0647, savedLocation.getLatitude());
        assertEquals(19.9450, savedLocation.getLongitude());
        assertNotNull(savedLocation.getTimestamp());
    }

    @Test
    void getLatestLocations_ShouldReturnLocationCollection() throws Exception {
        LocationController.PatrolLocation location = new LocationController.PatrolLocation();
        location.setPatrolId("patrol-02");
        location.setLatitude(52.2297);
        location.setLongitude(21.0122);

        when(locationService.getValues()).thenReturn(Collections.singletonList(location));

        mockMvc.perform(get("/api/location/latest"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].patrolId").value("patrol-02"))
                .andExpect(jsonPath("$[0].latitude").value(52.2297))
                .andExpect(jsonPath("$[0].longitude").value(21.0122));
    }
}