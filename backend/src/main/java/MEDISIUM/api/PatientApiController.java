package MEDISIUM.api;

import java.net.URI;
import java.util.List;

import MEDISIUM.Patient;
import MEDISIUM.PatientRepository;
import MEDISIUM.AppointmentRepository;
import MEDISIUM.BillRepository;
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
@RequestMapping("/api/patients")
public class PatientApiController {
    private final PatientRepository patients;
    private final AppointmentRepository appointments;
    private final MedicalRecordRepository records;
    private final PrescriptionRepository prescriptions;
    private final BillRepository bills;

    public PatientApiController(PatientRepository patients, AppointmentRepository appointments,
            MedicalRecordRepository records, PrescriptionRepository prescriptions, BillRepository bills) {
        this.patients = patients;
        this.appointments = appointments;
        this.records = records;
        this.prescriptions = prescriptions;
        this.bills = bills;
    }

    @GetMapping
    public List<Patient> list(@RequestParam(required = false) String name) {
        if (name == null || name.isBlank()) return patients.findAll();
        String query = name.toLowerCase();
        return patients.findAll().stream()
                .filter(patient -> patient.getName() != null && patient.getName().toLowerCase().contains(query))
                .toList();
    }

    @GetMapping("/{id}")
    public Patient get(@PathVariable Long id) {
        return patients.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Patient not found"));
    }

    @PostMapping
    public ResponseEntity<Patient> create(@Valid @RequestBody Patient patient) {
        patient.setId(null);
        Patient saved = patients.save(patient);
        return ResponseEntity.created(URI.create("/api/patients/" + saved.getId())).body(saved);
    }

    @PutMapping("/{id}")
    public Patient update(@PathVariable Long id, @Valid @RequestBody Patient patient) {
        if (!patients.existsById(id)) {
            throw new ResponseStatusException(NOT_FOUND, "Patient not found");
        }
        patient.setId(id);
        return patients.save(patient);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        if (!patients.existsById(id)) {
            throw new ResponseStatusException(NOT_FOUND, "Patient not found");
        }
        if (!appointments.findByPatientId(id).isEmpty() || !records.findByPatientId(id).isEmpty()
                || !prescriptions.findByPatientId(id).isEmpty() || !bills.findByPatientId(id).isEmpty()) {
            throw new ResponseStatusException(CONFLICT, "Patient has linked records and cannot be deleted");
        }
        patients.deleteById(id);
        return ResponseEntity.noContent().build();
    }
}
