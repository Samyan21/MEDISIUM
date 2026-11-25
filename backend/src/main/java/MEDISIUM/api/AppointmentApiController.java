package MEDISIUM.api;

import java.net.URI;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Duration;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Objects;

import MEDISIUM.Appointment;
import MEDISIUM.AppointmentRepository;
import MEDISIUM.Doctor;
import MEDISIUM.DoctorRepository;
import MEDISIUM.BillRepository;
import MEDISIUM.MedicalRecordRepository;
import MEDISIUM.N8nWebhookService;
import MEDISIUM.Patient;
import MEDISIUM.PatientRepository;
import MEDISIUM.PrescriptionRepository;
import MEDISIUM.SchedulingService;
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
import org.springframework.transaction.annotation.Transactional;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.CONFLICT;

@RestController
@RequestMapping("/api/appointments")
public class AppointmentApiController {
    private final AppointmentRepository appointments;
    private final PatientRepository patients;
    private final DoctorRepository doctors;
    private final SchedulingService scheduling;
    private final MedicalRecordRepository records;
    private final PrescriptionRepository prescriptions;
    private final BillRepository bills;
    private final N8nWebhookService n8nWebhookService;

    public AppointmentApiController(AppointmentRepository appointments, PatientRepository patients,
            DoctorRepository doctors, SchedulingService scheduling, MedicalRecordRepository records,
            PrescriptionRepository prescriptions, BillRepository bills, N8nWebhookService n8nWebhookService) {
        this.appointments = appointments;
        this.patients = patients;
        this.doctors = doctors;
        this.scheduling = scheduling;
        this.records = records;
        this.prescriptions = prescriptions;
        this.bills = bills;
        this.n8nWebhookService = n8nWebhookService;
    }

    @GetMapping
    public List<Appointment> list(@RequestParam(required = false) Long patientId,
            @RequestParam(required = false) Long doctorId, @RequestParam(required = false) String date,
            @RequestParam(required = false) String status) {
        return appointments.findAll().stream()
                .filter(appointment -> patientId == null || patientId.equals(appointment.getPatientId()))
                .filter(appointment -> doctorId == null || doctorId.equals(appointment.getDoctorId()))
                .filter(appointment -> date == null || date.isBlank() || date.equals(appointment.getAppointmentDate()))
                .filter(appointment -> status == null || status.isBlank()
                        || status.equalsIgnoreCase(appointment.getStatus()))
                .toList();
    }

    @GetMapping("/{id}")
    public Appointment get(@PathVariable Long id) {
        return findAppointment(id);
    }

    @GetMapping("/available-slots")
    public List<LocalTime> availableSlots(@RequestParam Long doctorId, @RequestParam String date) {
        Doctor doctor = findDoctor(doctorId);
        LocalDate parsedDate = parseDate(date);
        requireAvailableDoctor(doctor, parsedDate);
        return scheduling.findAvailableSlots(doctorId, date, durationFor(doctor));
    }

    @PostMapping
    @Transactional
    public ResponseEntity<Appointment> create(@Valid @RequestBody Appointment appointment) {
        appointment.setId(null);
        requireAppointmentReferences(appointment);
        Doctor selectedDoctor = findDoctor(appointment.getDoctorId());
        scheduling.lockDoctorSchedules(selectedDoctor.getId());
        validateAppointment(appointment, null);
        Appointment saved = appointments.save(appointment);
        scheduling.recalculateQueue(saved.getDoctorId(), saved.getAppointmentDate());
        Patient patient = patients.findById(saved.getPatientId())
                .orElseThrow(() -> new ResponseStatusException(BAD_REQUEST, "Patient does not exist"));
        n8nWebhookService.sendAppointmentCreatedEventAfterCommit(saved.getId(), patient.getId(),
                selectedDoctor.getId(), saved.getAppointmentDate(), saved.getAppointmentTime(),
                saved.getReason(), patient.getName(), patient.getEmail(), selectedDoctor.getName(),
                selectedDoctor.getSpecialization());
        return ResponseEntity.created(URI.create("/api/appointments/" + saved.getId())).body(saved);
    }

    @PutMapping("/{id}")
    @Transactional
    public Appointment update(@PathVariable Long id, @Valid @RequestBody Appointment appointment) {
        Appointment existing = findAppointment(id);
        Long oldDoctorId = existing.getDoctorId();
        String oldDate = existing.getAppointmentDate();
        requireAppointmentReferences(appointment);
        Doctor selectedDoctor = findDoctor(appointment.getDoctorId());
        scheduling.lockDoctorSchedules(oldDoctorId, selectedDoctor.getId());
        appointment.setId(id);
        validateAppointment(appointment, id);
        Appointment updated = appointments.save(appointment);
        scheduling.recalculateQueue(updated.getDoctorId(), updated.getAppointmentDate());
        if (!Objects.equals(oldDoctorId, updated.getDoctorId())
                || !Objects.equals(oldDate, updated.getAppointmentDate())) {
            scheduling.recalculateQueue(oldDoctorId, oldDate);
        }
        return updated;
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        Appointment existing = findAppointment(id);
        if (!records.findByAppointmentId(id).isEmpty() || !prescriptions.findByAppointmentId(id).isEmpty()
                || !bills.findByAppointmentId(id).isEmpty()) {
            throw new ResponseStatusException(CONFLICT, "Appointment has linked clinical or billing records");
        }
        scheduling.lockDoctorSchedules(existing.getDoctorId());
        appointments.deleteById(id);
        Doctor doctor = doctors.findById(existing.getDoctorId()).orElse(null);
        if (doctor != null) {
            scheduling.recalculateQueue(existing.getDoctorId(), existing.getAppointmentDate());
        }
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/cancel")
    @Transactional
    public Appointment cancel(@PathVariable Long id) {
        Appointment appointment = findAppointment(id);
        scheduling.lockDoctorSchedules(appointment.getDoctorId());
        appointment.setStatus("Cancelled");
        Appointment cancelled = appointments.save(appointment);
        Doctor doctor = doctors.findById(cancelled.getDoctorId()).orElse(null);
        if (doctor != null) {
            scheduling.recalculateQueue(cancelled.getDoctorId(), cancelled.getAppointmentDate());
        }
        return cancelled;
    }

    /**
     * Handle patient check-in for an appointment.
     */
    @PostMapping("/{id}/check-in")
    @Transactional
    public Appointment checkIn(@PathVariable Long id) {
        Appointment appointment = findAppointment(id);
        scheduling.lockDoctorSchedules(appointment.getDoctorId());
        // Set check-in time to now
        appointment.setCheckInTime(LocalDateTime.now());
        // Update status to Checked In if it was Scheduled
        if ("Scheduled".equalsIgnoreCase(appointment.getStatus())) {
            appointment.setStatus("Checked In");
        }
        Appointment checkedIn = appointments.save(appointment);
        Doctor doctor = doctors.findById(checkedIn.getDoctorId()).orElse(null);
        if (doctor != null) {
            scheduling.recalculateQueue(doctor.getId(), checkedIn.getAppointmentDate());
        }
        return checkedIn;
    }

    /**
     * Start consultation for an appointment.
     */
    @PostMapping("/{id}/start-consultation")
    @Transactional
    public Appointment startConsultation(@PathVariable Long id) {
        Appointment appointment = findAppointment(id);
        scheduling.lockDoctorSchedules(appointment.getDoctorId());
        // Set consultation start time to now
        appointment.setConsultationStartTime(LocalDateTime.now());
        // Update status to In Consultation
        appointment.setStatus("In Consultation");
        Appointment started = appointments.save(appointment);
        Doctor doctor = doctors.findById(started.getDoctorId()).orElse(null);
        if (doctor != null) {
            scheduling.recalculateQueue(doctor.getId(), started.getAppointmentDate());
        }
        return started;
    }

    /**
     * Complete consultation for an appointment.
     */
    @PostMapping("/{id}/complete-consultation")
    @Transactional
    public Appointment completeConsultation(@PathVariable Long id) {
        Appointment appointment = findAppointment(id);
        scheduling.lockDoctorSchedules(appointment.getDoctorId());
        // Set consultation end time to now
        appointment.setConsultationEndTime(LocalDateTime.now());
        // Calculate actual consultation duration
        if (appointment.getConsultationStartTime() != null) {
            Duration duration = Duration.between(
                    appointment.getConsultationStartTime(),
                    appointment.getConsultationEndTime());
            appointment.setActualConsultationDuration((int) duration.toMinutes());
        }
        // Update status to Completed
        appointment.setStatus("Completed");
        Appointment completed = appointments.save(appointment);
        Doctor doctor = doctors.findById(completed.getDoctorId()).orElse(null);
        if (doctor != null) {
            scheduling.recalculateQueue(doctor.getId(), completed.getAppointmentDate());
        }
        return completed;
    }

    private void validateAppointment(Appointment appointment, Long excludedId) {
        if (!patients.existsById(appointment.getPatientId())) {
            throw new ResponseStatusException(BAD_REQUEST, "Patient does not exist");
        }
        Doctor doctor = findDoctor(appointment.getDoctorId());
        LocalDate date = parseDate(appointment.getAppointmentDate());
        LocalTime time;
        try {
            time = LocalTime.parse(appointment.getAppointmentTime());
        } catch (DateTimeParseException exception) {
            throw new ResponseStatusException(BAD_REQUEST, "Appointment time must use HH:mm format");
        }
        requireAvailableDoctor(doctor, date);
        if (!scheduling.isTimeAvailable(doctor.getId(), date.toString(), time.toString(), durationFor(doctor),
                excludedId)) {
            throw new ResponseStatusException(BAD_REQUEST, "The selected appointment slot is unavailable");
        }
        if (appointment.getStatus() == null || appointment.getStatus().isBlank()) {
            appointment.setStatus("Scheduled");
        }
        if (appointment.getPriority() == null || appointment.getPriority().isBlank()) {
            appointment.setPriority("Normal");
        }
    }

    private void requireAppointmentReferences(Appointment appointment) {
        if (!patients.existsById(appointment.getPatientId()) || !doctors.existsById(appointment.getDoctorId())) {
            throw new ResponseStatusException(BAD_REQUEST, "Patient or doctor does not exist");
        }
    }

    private void requireAvailableDoctor(Doctor doctor, LocalDate date) {
        if (!"Available".equalsIgnoreCase(doctor.getStatus())) {
            throw new ResponseStatusException(BAD_REQUEST, "Doctor is currently unavailable");
        }
        DayOfWeek dayOfWeek = date.getDayOfWeek();
        String day = dayOfWeek.name().substring(0, 3);
        String availableDays = doctor.getAvailableDays();
        if (availableDays == null || !availableDays.toLowerCase().contains(day.toLowerCase())) {
            throw new ResponseStatusException(BAD_REQUEST, "Doctor is not available on " + day);
        }
    }

    private LocalDate parseDate(String value) {
        try {
            LocalDate date = LocalDate.parse(value);
            if (date.isBefore(LocalDate.now())) {
                throw new ResponseStatusException(BAD_REQUEST, "Appointment date cannot be in the past");
            }
            return date;
        } catch (DateTimeParseException exception) {
            throw new ResponseStatusException(BAD_REQUEST, "Appointment date must use yyyy-MM-dd format");
        }
    }

    private int durationFor(Doctor doctor) {
        return doctor.getConsultationDuration() > 0 ? doctor.getConsultationDuration() : 30;
    }

    private Doctor findDoctor(Long id) {
        return doctors.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Doctor not found"));
    }

    private Appointment findAppointment(Long id) {
        return appointments.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Appointment not found"));
    }
}
