package MEDISIUM;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AmbulanceRequestRepository extends JpaRepository<AmbulanceRequest, Long> {
    List<AmbulanceRequest> findAllByOrderByCreatedAtDesc();
    Optional<AmbulanceRequest> findByTrackingToken(String trackingToken);
}
