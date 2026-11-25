package MEDISIUM.api;

import java.net.URI;
import java.util.List;

import MEDISIUM.Doctor;
import MEDISIUM.DoctorRepository;
import MEDISIUM.AppointmentRepository;
import MEDISIUM.MedicalRecordRepository;
import MEDISIUM.PrescriptionRepository;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.CONFLICT;

@RestController
@RequestMapping("/api/doctors")
public class DoctorApiController {
    private final DoctorRepository doctors;
    private final AppointmentRepository appointments;
    private final MedicalRecordRepository records;
    private final PrescriptionRepository prescriptions;

    public DoctorApiController(DoctorRepository doctors, AppointmentRepository appointments,
            MedicalRecordRepository records, PrescriptionRepository prescriptions) {
        this.doctors = doctors;
        this.appointments = appointments;
        this.records = records;
        this.prescriptions = prescriptions;
    }

    @GetMapping
    public List<Doctor> list(@RequestParam(required = false) String department,
            @RequestParam(required = false) String status) {
        return doctors.findAll().stream()
                .filter(doctor -> department == null || department.isBlank()
                        || department.equalsIgnoreCase(doctor.getDepartment()))
                .filter(doctor -> status == null || status.isBlank()
                        || status.equalsIgnoreCase(doctor.getStatus()))
                .toList();
    }

    @GetMapping("/{id}")
    public Doctor get(@PathVariable Long id) {
        return doctors.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Doctor not found"));
    }

    @PostMapping
    public ResponseEntity<Doctor> create(@Valid @RequestBody Doctor doctor) {
        doctor.setId(null);
        Doctor saved = doctors.save(doctor);
        return ResponseEntity.created(URI.create("/api/doctors/" + saved.getId())).body(saved);
    }

    @PutMapping("/{id}")
    public Doctor update(@PathVariable Long id, @Valid @RequestBody Doctor doctor) {
        if (!doctors.existsById(id)) {
            throw new ResponseStatusException(NOT_FOUND, "Doctor not found");
        }
        doctor.setId(id);
        return doctors.save(doctor);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        if (!doctors.existsById(id)) {
            throw new ResponseStatusException(NOT_FOUND, "Doctor not found");
        }
        if (!appointments.findByDoctorId(id).isEmpty() || !records.findByDoctorId(id).isEmpty()
                || !prescriptions.findByDoctorId(id).isEmpty()) {
            throw new ResponseStatusException(CONFLICT, "Doctor has linked records and cannot be deleted");
        }
        doctors.deleteById(id);
        return ResponseEntity.noContent().build();
    }
}
