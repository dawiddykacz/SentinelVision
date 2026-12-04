package pk.computer.vision.backend.models;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "security_events")
public class SecurityEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String cameraId;
    private String eventType;
    private Double confidence;
    private LocalDateTime timestamp;
    private String status; // NEW, ACCEPTED, REJECTED
    @Column(columnDefinition = "TEXT")
    private String frameData;

    public SecurityEvent() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getCameraId() { return cameraId; }
    public String getFrameData() { return frameData; }
    public void setFrameData(String frameData) { this.frameData = frameData; }
    public void setCameraId(String cameraId) { this.cameraId = cameraId; }
    public String getEventType() { return eventType; }
    public void setEventType(String eventType) { this.eventType = eventType; }
    public Double getConfidence() { return confidence; }
    public void setConfidence(Double confidence) { this.confidence = confidence; }
    public LocalDateTime getTimestamp() { return timestamp; }
    public void setTimestamp(LocalDateTime timestamp) { this.timestamp = timestamp; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}