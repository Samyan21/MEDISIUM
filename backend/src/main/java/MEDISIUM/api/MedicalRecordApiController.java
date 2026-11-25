package MEDISIUM.api;

import java.net.URI;
import java.util.List;
import java.util.Objects;

import MEDISIUM.Appointment;
import MEDISIUM.AppointmentRepository;
import MEDISIUM.DoctorRepository;
import MEDISIUM.MedicalRecord;
import MEDISIUM.MedicalRecordRepository;
import MEDISIUM.PatientRepository;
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
@RequestMapping("/api/medical-records")
public class MedicalRecordApiController {
    private final MedicalRecordRepository records;
    private final PatientRepository patients;
    private final DoctorRepository doctors;
    private final AppointmentRepository appointments;

    public MedicalRecordApiController(MedicalRecordRepository records, PatientRepository patients,
            DoctorRepository doctors, AppointmentRepository appointments) {
        this.records = records;
        this.patients = patients;
        this.doctors = doctors;
        this.appointments = appointments;
    }

    @GetMapping
    public List<MedicalRecord> list(@RequestParam(required = false) Long patientId,
            @RequestParam(required = false) Long doctorId, @RequestParam(required = false) Long appointmentId) {
        return records.findAll().stream()
                .filter(record -> patientId == null || patientId.equals(record.getPatientId()))
                .filter(record -> doctorId == null || doctorId.equals(record.getDoctorId()))
                .filter(record -> appointmentId == null || appointmentId.equals(record.getAppointmentId()))
                .toList();
    }

    @GetMapping("/{id}")
    public MedicalRecord get(@PathVariable Long id) { return findRecord(id); }

    @PostMapping
    public ResponseEntity<MedicalRecord> create(@Valid @RequestBody MedicalRecord record) {
        record.setId(null);
        validateReferences(record);
        MedicalRecord saved = records.save(record);
        return ResponseEntity.created(URI.create("/api/medical-records/" + saved.getId())).body(saved);
    }

    @PutMapping("/{id}")
    public MedicalRecord update(@PathVariable Long id, @Valid @RequestBody MedicalRecord record) {
        findRecord(id);
        record.setId(id);
        validateReferences(record);
        return records.save(record);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        findRecord(id);
        records.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    private void validateReferences(MedicalRecord record) {
        if (!patients.existsById(record.getPatientId()) || !doctors.existsById(record.getDoctorId())) {
            throw new ResponseStatusException(BAD_REQUEST, "Patient or doctor does not exist");
        }
        Appointment appointment = appointments.findById(record.getAppointmentId())
                .orElseThrow(() -> new ResponseStatusException(BAD_REQUEST, "Appointment does not exist"));
        if (!Objects.equals(appointment.getPatientId(), record.getPatientId())
                || !Objects.equals(appointment.getDoctorId(), record.getDoctorId())) {
            throw new ResponseStatusException(BAD_REQUEST, "Record patient and doctor must match the appointment");
        }
    }

    private MedicalRecord findRecord(Long id) {
        return records.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Medical record not found"));
    }
}
