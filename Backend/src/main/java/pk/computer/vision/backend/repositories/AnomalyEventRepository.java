package pk.computer.vision.backend.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import pk.computer.vision.backend.models.AnomalyEvent;

@Repository
public interface AnomalyEventRepository extends JpaRepository<AnomalyEvent, Long> {


}