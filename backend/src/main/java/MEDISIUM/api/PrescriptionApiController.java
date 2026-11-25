package MEDISIUM.api;

import java.net.URI;
import java.util.List;
import java.util.Objects;

import MEDISIUM.Appointment;
import MEDISIUM.AppointmentRepository;
import MEDISIUM.DoctorRepository;
import MEDISIUM.PatientRepository;
import MEDISIUM.Prescription;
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
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@RestController
@RequestMapping("/api/prescriptions")
public class PrescriptionApiController {
    private final PrescriptionRepository prescriptions;
    private final PatientRepository patients;
    private final DoctorRepository doctors;
    private final AppointmentRepository appointments;

    public PrescriptionApiController(PrescriptionRepository prescriptions, PatientRepository patients,
            DoctorRepository doctors, AppointmentRepository appointments) {
        this.prescriptions = prescriptions;
        this.patients = patients;
        this.doctors = doctors;
        this.appointments = appointments;
    }

    @GetMapping
    public List<Prescription> list(@RequestParam(required = false) Long patientId,
            @RequestParam(required = false) Long doctorId, @RequestParam(required = false) Long appointmentId) {
        return prescriptions.findAll().stream()
                .filter(prescription -> patientId == null || patientId.equals(prescription.getPatientId()))
                .filter(prescription -> doctorId == null || doctorId.equals(prescription.getDoctorId()))
                .filter(prescription -> appointmentId == null || appointmentId.equals(prescription.getAppointmentId()))
                .toList();
    }

    @GetMapping("/{id}")
    public Prescription get(@PathVariable Long id) { return findPrescription(id); }

    @PostMapping
    public ResponseEntity<Prescription> create(@Valid @RequestBody Prescription prescription) {
        prescription.setId(null);
        validateReferences(prescription);
        Prescription saved = prescriptions.save(prescription);
        return ResponseEntity.created(URI.create("/api/prescriptions/" + saved.getId())).body(saved);
    }

    @PutMapping("/{id}")
    public Prescription update(@PathVariable Long id, @Valid @RequestBody Prescription prescription) {
        findPrescription(id);
        prescription.setId(id);
        validateReferences(prescription);
        return prescriptions.save(prescription);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        findPrescription(id);
        prescriptions.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    private void validateReferences(Prescription prescription) {
        if (!patients.existsById(prescription.getPatientId()) || !doctors.existsById(prescription.getDoctorId())) {
            throw new ResponseStatusException(BAD_REQUEST, "Patient or doctor does not exist");
        }
        Appointment appointment = appointments.findById(prescription.getAppointmentId())
                .orElseThrow(() -> new ResponseStatusException(BAD_REQUEST, "Appointment does not exist"));
        if (!Objects.equals(appointment.getPatientId(), prescription.getPatientId())
                || !Objects.equals(appointment.getDoctorId(), prescription.getDoctorId())) {
            throw new ResponseStatusException(BAD_REQUEST, "Prescription patient and doctor must match the appointment");
        }
    }

    private Prescription findPrescription(Long id) {
        return prescriptions.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Prescription not found"));
    }
}
