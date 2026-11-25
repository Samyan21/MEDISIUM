package MEDISIUM.api;

import java.security.Principal;
import java.util.List;

import MEDISIUM.Appointment;
import MEDISIUM.AppointmentRepository;
import MEDISIUM.Doctor;
import MEDISIUM.MedicalRecord;
import MEDISIUM.MedicalRecordRepository;
import MEDISIUM.PortalProfileService;
import MEDISIUM.Prescription;
import MEDISIUM.PrescriptionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/doctor")
public class DoctorWorkspaceApiController {
    private final PortalProfileService profiles;
    private final AppointmentRepository appointments;
    private final MedicalRecordRepository records;
    private final PrescriptionRepository prescriptions;

    public DoctorWorkspaceApiController(PortalProfileService profiles, AppointmentRepository appointments,
            MedicalRecordRepository records, PrescriptionRepository prescriptions) {
        this.profiles = profiles;
        this.appointments = appointments;
        this.records = records;
        this.prescriptions = prescriptions;
    }

    @GetMapping("/appointments")
    public List<Appointment> appointments(Principal principal) {
        Doctor doctor = requireDoctor(principal);
        return appointments.findByDoctorId(doctor.getId());
    }

    @GetMapping("/records")
    public List<MedicalRecord> records(Principal principal) {
        Doctor doctor = requireDoctor(principal);
        return records.findByDoctorId(doctor.getId());
    }

    @GetMapping("/prescriptions")
    public List<Prescription> prescriptions(Principal principal) {
        Doctor doctor = requireDoctor(principal);
        return prescriptions.findByDoctorId(doctor.getId());
    }

    private Doctor requireDoctor(Principal principal) {
        return profiles.doctorFor(principal.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Doctor account is not linked to a unique doctor profile"));
    }
}
