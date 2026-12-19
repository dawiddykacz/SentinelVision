package pk.computer.vision.backend.controllers;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import pk.computer.vision.backend.models.AnomalyEvent;
import pk.computer.vision.backend.repositories.AnomalyEventRepository;
import pk.computer.vision.backend.services.CooldownService;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
public class EventControllerTest {

    private MockMvc mockMvc;

    @Mock
    private AnomalyEventRepository repository;

    @Mock
    private CooldownService cooldownService;

    @InjectMocks
    private EventController eventController;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(eventController)
                .defaultResponseCharacterEncoding(StandardCharsets.UTF_8)
                .build();
    }

    @Test
    void getAllEvents_ShouldReturnEventList() throws Exception {
        AnomalyEvent event = new AnomalyEvent();
        event.setId(1L);
        event.setCameraId("cam-01");

        when(repository.findAll()).thenReturn(Collections.singletonList(event));

        mockMvc.perform(get("/api/events"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].cameraId").value("cam-01"));
    }

    @Test
    void updateStatus_WhenEventNotFound_ShouldReturn404() throws Exception {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        mockMvc.perform(put("/api/events/99/status")
                        .param("status", "ACCEPTED"))
                .andExpect(status().isNotFound());
    }

    @Test
    void updateStatus_WhenStatusAccepted_ShouldSaveAndApplyCooldown() throws Exception {
        AnomalyEvent event = new AnomalyEvent();
        event.setId(1L);
        event.setCameraId("cam-01");

        when(repository.findById(1L)).thenReturn(Optional.of(event));

        mockMvc.perform(put("/api/events/1/status")
                        .param("status", "ACCEPTED"))
                .andExpect(status().isOk());

        verify(repository, times(1)).save(event);
        verify(cooldownService, times(1)).applyCooldown("cam-01", 5);
    }

    @Test
    void updateStatus_WhenStatusRejected_ShouldSaveWithoutCooldown() throws Exception {
        AnomalyEvent event = new AnomalyEvent();
        event.setId(2L);
        event.setCameraId("cam-02");

        when(repository.findById(2L)).thenReturn(Optional.of(event));

        mockMvc.perform(put("/api/events/2/status")
                        .param("status", "REJECTED"))
                .andExpect(status().isOk());

        verify(repository, times(1)).save(event);
        verify(cooldownService, never()).applyCooldown(anyString(), anyInt());
    }

    @Test
    void getHotspots_ShouldReturnRankedCountsForAcceptedEvents() throws Exception {
        AnomalyEvent event1 = new AnomalyEvent();
        event1.setCameraId("cam-01");
        event1.setStatus("ACCEPTED");

        AnomalyEvent event2 = new AnomalyEvent();
        event2.setCameraId("cam-01");
        event2.setStatus("ACCEPTED");

        AnomalyEvent event3 = new AnomalyEvent();
        event3.setCameraId("cam-02");
        event3.setStatus("ACCEPTED");

        AnomalyEvent event4 = new AnomalyEvent();
        event4.setCameraId("cam-03");
        event4.setStatus("REJECTED");

        when(repository.findAll()).thenReturn(Arrays.asList(event1, event2, event3, event4));

        mockMvc.perform(get("/api/events/hotspots"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].cameraId").value("cam-01"))
                .andExpect(jsonPath("$[0].count").value(2))
                .andExpect(jsonPath("$[1].cameraId").value("cam-02"))
                .andExpect(jsonPath("$[1].count").value(1))
                .andExpect(jsonPath("$[2]").doesNotExist());
    }

    @Test
    void getAllEvents_ShouldFilterByCameraDateAndType() throws Exception {
        AnomalyEvent event1 = new AnomalyEvent();
        event1.setId(1L);
        event1.setCameraId("cam-north-01");
        event1.setEventType("FALL_DETECTED");
        event1.setStatus("NEW");
        event1.setTimestamp(java.time.LocalDateTime.of(2026, 12, 10, 14, 0));

        AnomalyEvent event2 = new AnomalyEvent();
        event2.setId(2L);
        event2.setCameraId("cam-south-02");
        event2.setEventType("DANGEROUS_ITEM");
        event2.setStatus("ACCEPTED");
        event2.setTimestamp(java.time.LocalDateTime.of(2026, 12, 18, 10, 0));

        when(repository.findAll()).thenReturn(Arrays.asList(event1, event2));

        mockMvc.perform(get("/api/events")
                        .param("cameraId", "south")
                        .param("from", "2026-12-15")
                        .param("to", "2026-12-19")
                        .param("eventType", "DANGEROUS_ITEM"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(2));
    }
}