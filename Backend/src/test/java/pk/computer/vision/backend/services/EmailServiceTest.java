package pk.computer.vision.backend.services;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class EmailServiceTest {

    @Mock
    private JavaMailSender mailSender;

    @InjectMocks
    private EmailService emailService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(emailService, "fromEmail", "system@sentinel.com");
        ReflectionTestUtils.setField(emailService, "toEmail", "admin@sentinel.com");
    }

    @Test
    void sendAlertEmail_ShouldSendEmailWithCorrectContent() {
        emailService.sendAlertEmail("DANGEROUS_ITEM", "cam-01", 0.85);

        ArgumentCaptor<SimpleMailMessage> messageCaptor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, times(1)).send(messageCaptor.capture());

        SimpleMailMessage capturedMessage = messageCaptor.getValue();

        assertEquals("system@sentinel.com", capturedMessage.getFrom());
        assertNotNull(capturedMessage.getTo());
        assertEquals("admin@sentinel.com", capturedMessage.getTo()[0]);
        assertEquals("🚨 ALARM MONITORINGU: DANGEROUS_ITEM", capturedMessage.getSubject());
        assertNotNull(capturedMessage.getText());
        assertTrue(capturedMessage.getText().contains("Typ: DANGEROUS_ITEM"));
        assertTrue(capturedMessage.getText().contains("Kamera: cam-01"));
        assertTrue(capturedMessage.getText().contains("Pewność modelu: 85.00%"));
    }

    @Test
    void sendAlertEmail_WhenMailSenderThrowsException_ShouldHandleGracefully() {
        doThrow(new RuntimeException("SMTP connection failed")).when(mailSender).send(any(SimpleMailMessage.class));

        emailService.sendAlertEmail("FIGHT", "cam-02", 0.99);

        verify(mailSender, times(1)).send(any(SimpleMailMessage.class));
    }
}