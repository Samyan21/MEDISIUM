package MEDISIUM;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PatientRepository extends JpaRepository<Patient, Long> {
    Patient findByEmail(String email);
    Patient findByName(String name);
    List<Patient> findAllByEmailIgnoreCase(String email);
}
