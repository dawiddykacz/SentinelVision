package pk.computer.vision.backend.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import pk.computer.vision.backend.models.SecurityEvent;
import java.util.List;

public interface EventRepository extends JpaRepository<SecurityEvent, Long> {
    List<SecurityEvent> findAllByOrderByTimestampDesc();

    @Query("SELECT e.cameraId, COUNT(e) FROM SecurityEvent e GROUP BY e.cameraId ORDER BY COUNT(e) DESC")
    List<Object[]> getHotspots();
}