package pk.computer.vision.backend.services;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.Locale;

@Service
public class EmailService {
    @Autowired
    private JavaMailSender mailSender;

    @Value("${app.mail.from}")
    private String fromEmail;

    @Value("${app.mail.to}")
    private String toEmail;

    @Async
    public void sendAlertEmail(String eventType, String cameraId, Double confidence) {
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromEmail);
            message.setTo(toEmail);
            message.setSubject("🚨 ALARM MONITORINGU: " + eventType);
            message.setText(String.format(
                    Locale.US,
                    "Wykryto zagrożenie w systemie SentinelVision.\n\nTyp: %s\nKamera: %s\nPewność modelu: %.2f%%\n\nZaloguj się do panelu, aby zweryfikować zdarzenie.",
                    eventType, cameraId, confidence * 100));
            mailSender.send(message);
        } catch (Exception e) {
            System.err.println("Błąd wysyłania e-maila: " + e.getMessage());
        }
    }
}