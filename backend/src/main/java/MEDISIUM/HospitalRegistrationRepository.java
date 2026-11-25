package MEDISIUM;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface HospitalRegistrationRepository extends JpaRepository<HospitalRegistration, Long> {
    boolean existsByRegistrationNumberIgnoreCase(String registrationNumber);

    Optional<HospitalRegistration> findByUser_UsernameIgnoreCase(String username);
}
