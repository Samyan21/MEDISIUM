package MEDISIUM;

import java.util.Optional;

import org.springframework.stereotype.Service;

/** Resolves a signed-in patient or doctor to one unambiguous profile by account email. */
@Service
public class PortalProfileService {
    private final ApplicationUserRepository users;
    private final PatientRepository patients;
    private final DoctorRepository doctors;

    public PortalProfileService(ApplicationUserRepository users, PatientRepository patients,
            DoctorRepository doctors) {
        this.users = users;
        this.patients = patients;
        this.doctors = doctors;
    }

    public Optional<Patient> patientFor(String username) {
        return users.findByUsernameIgnoreCase(username)
                .filter(user -> user.getRole() == UserRole.PATIENT)
                .map(user -> user.getEmail())
                .filter(PortalProfileService::hasValue)
                .map(patients::findAllByEmailIgnoreCase)
                .filter(matches -> matches.size() == 1)
                .map(matches -> matches.get(0));
    }

    public Optional<Doctor> doctorFor(String username) {
        return users.findByUsernameIgnoreCase(username)
                .filter(user -> user.getRole() == UserRole.DOCTOR)
                .map(user -> user.getEmail())
                .filter(PortalProfileService::hasValue)
                .map(doctors::findAllByEmailIgnoreCase)
                .filter(matches -> matches.size() == 1)
                .map(matches -> matches.get(0));
    }

    private static boolean hasValue(String value) {
        return value != null && !value.isBlank();
    }
}
