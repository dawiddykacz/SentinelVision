package pk.computer.vision.backend.services;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pk.computer.vision.backend.controllers.LocationController.PatrolLocation;
import pk.computer.vision.backend.models.AnomalyEvent;
import pk.computer.vision.backend.repositories.AnomalyEventRepository;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class KafkaConsumerServiceTest {

    @Mock
    private AnomalyEventRepository eventRepository;

    @Mock
    private EmailService emailService;

    @Mock
    private LocationService locationService;

    @Mock
    private CooldownService cooldownService;

    @InjectMocks
    private KafkaConsumerService kafkaConsumerService;

    private String validJsonMessage;

    @BeforeEach
    void setUp() {
        validJsonMessage = "{" +
                "\"camera_id\":\"cam-01\"," +
                "\"frame_data\":\"base64_string_here\"," +
                "\"alerts\":[{\"type\":\"DANGEROUS_ITEM\",\"confidence\":0.85}]" +
                "}";
    }

    @Test
    void consumeSecurityEvents_WhenCameraMuted_ShouldNotProcess() {
        when(cooldownService.isMuted("cam-01")).thenReturn(true);

        kafkaConsumerService.consumeSecurityEvents(validJsonMessage);

        verify(eventRepository, never()).save(any(AnomalyEvent.class));
        verify(emailService, never()).sendAlertEmail(anyString(), anyString(), anyDouble());
    }

    @Test
    void consumeSecurityEvents_WhenValidMessageAndNoLocation_ShouldSaveWithoutCoordinates() {
        when(cooldownService.isMuted("cam-01")).thenReturn(false);
        when(locationService.getLocation("cam-01")).thenReturn(null);

        kafkaConsumerService.consumeSecurityEvents(validJsonMessage);

        ArgumentCaptor<AnomalyEvent> eventCaptor = ArgumentCaptor.forClass(AnomalyEvent.class);
        verify(eventRepository, times(1)).save(eventCaptor.capture());
        verify(emailService, times(1)).sendAlertEmail("DANGEROUS_ITEM", "cam-01", 0.85);

        AnomalyEvent savedEvent = eventCaptor.getValue();
        assertEquals("cam-01", savedEvent.getCameraId());
        assertEquals("DANGEROUS_ITEM", savedEvent.getEventType());
        assertEquals(0.85, savedEvent.getConfidence());
        assertEquals("NEW", savedEvent.getStatus());
        assertEquals("base64_string_here", savedEvent.getFrameData());
        assertNull(savedEvent.getLatitude());
        assertNull(savedEvent.getLongitude());
    }

    @Test
    void consumeSecurityEvents_WhenValidMessageAndLocationExists_ShouldSaveWithCoordinates() {
        String jsonMessage = "{" +
                "\"camera_id\":\"cam-02\"," +
                "\"frame_data\":\"frame\"," +
                "\"alerts\":[{\"type\":\"FIGHT\",\"confidence\":0.90}]" +
                "}";

        PatrolLocation location = new PatrolLocation();
        location.setLatitude(50.0647);
        location.setLongitude(19.9450);

        when(cooldownService.isMuted("cam-02")).thenReturn(false);
        when(locationService.getLocation("cam-02")).thenReturn(location);

        kafkaConsumerService.consumeSecurityEvents(jsonMessage);

        ArgumentCaptor<AnomalyEvent> eventCaptor = ArgumentCaptor.forClass(AnomalyEvent.class);
        verify(eventRepository, times(1)).save(eventCaptor.capture());

        AnomalyEvent savedEvent = eventCaptor.getValue();
        assertEquals("cam-02", savedEvent.getCameraId());
        assertEquals(50.0647, savedEvent.getLatitude());
        assertEquals(19.9450, savedEvent.getLongitude());
    }

    @Test
    void consumeSecurityEvents_WhenSpamDetected_ShouldThrottleAndNotSave() {
        String jsonMessage = "{" +
                "\"camera_id\":\"cam-03\"," +
                "\"frame_data\":\"frame\"," +
                "\"alerts\":[{\"type\":\"FIRE\",\"confidence\":0.95}]" +
                "}";

        when(cooldownService.isMuted("cam-03")).thenReturn(false);

        kafkaConsumerService.consumeSecurityEvents(jsonMessage);
        kafkaConsumerService.consumeSecurityEvents(jsonMessage);
        kafkaConsumerService.consumeSecurityEvents(jsonMessage);

        verify(eventRepository, times(1)).save(any(AnomalyEvent.class));
        verify(emailService, times(1)).sendAlertEmail("FIRE", "cam-03", 0.95);
    }

    @Test
    void consumeSecurityEvents_WhenMultipleDifferentAlerts_ShouldProcessBoth() {
        String jsonMessage = "{" +
                "\"camera_id\":\"cam-04\"," +
                "\"frame_data\":\"frame\"," +
                "\"alerts\":[" +
                "{\"type\":\"PERSON\",\"confidence\":0.70}," +
                "{\"type\":\"WEAPON\",\"confidence\":0.80}" +
                "]" +
                "}";

        when(cooldownService.isMuted("cam-04")).thenReturn(false);

        kafkaConsumerService.consumeSecurityEvents(jsonMessage);

        verify(eventRepository, times(2)).save(any(AnomalyEvent.class));
        verify(emailService, times(1)).sendAlertEmail("PERSON", "cam-04", 0.70);
        verify(emailService, times(1)).sendAlertEmail("WEAPON", "cam-04", 0.80);
    }

    @Test
    void consumeSecurityEvents_WhenInvalidJson_ShouldNotThrowException() {
        String invalidJson = "{ invalid_json: true }";

        kafkaConsumerService.consumeSecurityEvents(invalidJson);

        verify(eventRepository, never()).save(any(AnomalyEvent.class));
    }
}