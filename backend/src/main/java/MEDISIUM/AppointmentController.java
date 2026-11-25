package MEDISIUM;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Duration;
import java.util.List;

import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PathVariable;

@Controller
public class AppointmentController {

    private final AppointmentRepository appointmentRepository;
    private final PatientRepository patientRepository;
    private final DoctorRepository doctorRepository;
    private final SchedulingService schedulingService;
    private final MedicalRecordRepository medicalRecordRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final BillRepository billRepository;
    private final N8nWebhookService n8nWebhookService;

    public AppointmentController(
            AppointmentRepository appointmentRepository,
            PatientRepository patientRepository,
            DoctorRepository doctorRepository,
            SchedulingService schedulingService,
            MedicalRecordRepository medicalRecordRepository,
            PrescriptionRepository prescriptionRepository,
            BillRepository billRepository,
            N8nWebhookService n8nWebhookService) {

        this.appointmentRepository = appointmentRepository;
        this.patientRepository = patientRepository;
        this.doctorRepository = doctorRepository;
        this.schedulingService = schedulingService;
        this.medicalRecordRepository = medicalRecordRepository;
        this.prescriptionRepository = prescriptionRepository;
        this.billRepository = billRepository;
        this.n8nWebhookService = n8nWebhookService;
    }

    @GetMapping("/appointments")
    public String appointments(@RequestParam(required = false) Long edit, Model model) {

        loadFormData(model);

        model.addAttribute(
                "appointment",
                edit == null ? new Appointment() : appointmentRepository.findById(edit).orElseGet(Appointment::new));

        return "appointments";
    }

    /*
     * Find the earliest available appointment slot
     * for a selected doctor and date.
     */
    @GetMapping("/appointments/best-slot")
    public String findBestSlot(
            @RequestParam Long doctorId,
            @RequestParam String appointmentDate,
            Model model) {

        Doctor doctor = doctorRepository
                .findById(doctorId)
                .orElse(null);

        if (doctor == null) {

            model.addAttribute(
                    "error",
                    "Selected doctor does not exist.");

            loadFormData(model);

            model.addAttribute(
                    "appointment",
                    new Appointment());

            return "appointments";
        }

        if (!"Available".equalsIgnoreCase(
                doctor.getStatus())) {

            model.addAttribute(
                    "error",
                    "Selected doctor is currently unavailable.");

            loadFormData(model);

            model.addAttribute(
                    "appointment",
                    new Appointment());

            return "appointments";
        }

        LocalDate date;

        try {

            date = LocalDate.parse(
                    appointmentDate);

        } catch (Exception e) {

            model.addAttribute(
                    "error",
                    "Invalid appointment date.");

            loadFormData(model);

            model.addAttribute(
                    "appointment",
                    new Appointment());

            return "appointments";
        }

        DayOfWeek dayOfWeek = date.getDayOfWeek();

        String day = dayOfWeek
                .toString()
                .substring(0, 3);

        String availableDays = doctor.getAvailableDays();

        if (availableDays == null ||
                !availableDays
                        .toLowerCase()
                        .contains(day.toLowerCase())) {

            model.addAttribute(
                    "error",
                    "Doctor is not available on "
                            + day
                            + ".");

            loadFormData(model);

            model.addAttribute(
                    "appointment",
                    new Appointment());

            return "appointments";
        }

        int duration = doctor.getConsultationDuration();

        if (duration <= 0) {
            duration = 30;
        }

        LocalTime bestSlot = schedulingService.findBestAvailableSlot(
                doctorId,
                appointmentDate,
                duration);

        if (bestSlot == null) {

            model.addAttribute(
                    "error",
                    "No available appointment slot found "
                            + "between 9:00 AM and 5:00 PM.");

        } else {

            model.addAttribute(
                    "bestSlot",
                    bestSlot.toString());

            model.addAttribute(
                    "bestSlotDoctor",
                    doctor.getName());

            model.addAttribute(
                    "bestSlotDate",
                    appointmentDate);
        }

        loadFormData(model);

        model.addAttribute(
                "appointment",
                new Appointment());

        return "appointments";
    }

    @PostMapping("/appointments/add")
    @Transactional
    public String addAppointment(
            @ModelAttribute Appointment appointment,
            Model model) {

        Patient patient = appointment.getPatientId() == null
                ? null
                : patientRepository.findById(appointment.getPatientId()).orElse(null);
        if (patient == null) {
            model.addAttribute("error", "Selected patient does not exist.");
            loadFormData(model);
            return "appointments";
        }

        Doctor doctor = doctorRepository
                .findById(appointment.getDoctorId())
                .orElse(null);

        if (doctor == null) {

            model.addAttribute(
                    "error",
                    "Selected doctor does not exist.");

            loadFormData(model);

            return "appointments";
        }

        if (!"Available".equalsIgnoreCase(
                doctor.getStatus())) {

            model.addAttribute(
                    "error",
                    "Selected doctor is currently unavailable.");

            loadFormData(model);

            return "appointments";
        }

        schedulingService.lockDoctorSchedules(doctor.getId());

        LocalDate date;

        try {

            date = LocalDate.parse(
                    appointment.getAppointmentDate());

        } catch (Exception e) {

            model.addAttribute(
                    "error",
                    "Invalid appointment date.");

            loadFormData(model);

            return "appointments";
        }

        DayOfWeek dayOfWeek = date.getDayOfWeek();

        String day = dayOfWeek
                .toString()
                .substring(0, 3);

        String availableDays = doctor.getAvailableDays();

        if (availableDays == null ||
                !availableDays
                        .toLowerCase()
                        .contains(day.toLowerCase())) {

            model.addAttribute(
                    "error",
                    "Doctor is not available on "
                            + day
                            + ".");

            loadFormData(model);

            return "appointments";
        }

        LocalTime requestedStart;

        try {

            requestedStart = LocalTime.parse(
                    appointment.getAppointmentTime());

        } catch (Exception e) {

            model.addAttribute(
                    "error",
                    "Invalid appointment time.");

            loadFormData(model);

            return "appointments";
        }

        int duration = doctor.getConsultationDuration();

        if (duration <= 0) {
            duration = 30;
        }

        boolean available = schedulingService.isTimeAvailable(
                appointment.getDoctorId(),
                appointment.getAppointmentDate(),
                appointment.getAppointmentTime(),
                duration);

        if (!available) {

            LocalTime requestedEnd = requestedStart.plusMinutes(duration);

            model.addAttribute(
                    "error",
                    "Doctor already has an "
                            + "overlapping appointment from "
                            + requestedStart
                            + " to "
                            + requestedEnd
                            + ".");

            loadFormData(model);

            return "appointments";
        }

        List<Appointment> existingAppointments = appointmentRepository
                .findByDoctorIdAndAppointmentDate(
                        appointment.getDoctorId(),
                        appointment.getAppointmentDate());

        int newPriority = getPriorityValue(
                appointment.getPriority());

        int queuePosition = 1;

        for (Appointment existing : existingAppointments) {

            if ("Cancelled".equalsIgnoreCase(
                    existing.getStatus())) {

                continue;
            }

            int existingPriority = getPriorityValue(
                    existing.getPriority());

            if (existingPriority >= newPriority) {

                queuePosition++;
            }
        }

        int estimatedWaitTime = (queuePosition - 1) * duration;

        appointment.setQueuePosition(
                queuePosition);

        appointment.setEstimatedWaitTime(
                estimatedWaitTime);

        appointmentRepository.save(appointment);
        schedulingService.recalculateQueue(doctor.getId(), appointment.getAppointmentDate());

        n8nWebhookService.sendAppointmentCreatedEventAfterCommit(appointment.getId(), patient.getId(),
                doctor.getId(), appointment.getAppointmentDate(), appointment.getAppointmentTime(),
                appointment.getReason(), patient.getName(), patient.getEmail(), doctor.getName(),
                doctor.getSpecialization());

        return "redirect:/appointments";
    }

    @PostMapping("/appointments/cancel/{id}")
    @Transactional
    public String cancelAppointment(@PathVariable Long id) {
        appointmentRepository.findById(id).ifPresent(appointment -> {
            schedulingService.lockDoctorSchedules(appointment.getDoctorId());
            appointment.setStatus("Cancelled");
            appointmentRepository.save(appointment);
            doctorRepository.findById(appointment.getDoctorId()).ifPresent(doctor ->
                    schedulingService.recalculateQueue(doctor.getId(), appointment.getAppointmentDate()));
        });
        return "redirect:/appointments";
    }

    @PostMapping("/appointments/update/{id}")
    @Transactional
    public String updateAppointment(@PathVariable Long id, @ModelAttribute Appointment appointment, Model model) {
        Appointment previous = appointmentRepository.findById(id).orElse(null);
        if (previous == null) {
            return "redirect:/appointments?error=missing";
        }
        Long oldDoctorId = previous.getDoctorId();
        String oldDate = previous.getAppointmentDate();

        if (appointment.getPatientId() == null || !patientRepository.existsById(appointment.getPatientId())) {
            model.addAttribute("error", "Selected patient does not exist.");
            loadFormData(model);
            appointment.setId(id);
            return "appointments";
        }

        Doctor doctor = doctorRepository.findById(appointment.getDoctorId()).orElse(null);
        if (doctor == null || !"Available".equalsIgnoreCase(doctor.getStatus())) {
            model.addAttribute("error", "Choose an available doctor.");
            loadFormData(model);
            appointment.setId(id);
            return "appointments";
        }

        schedulingService.lockDoctorSchedules(oldDoctorId, doctor.getId());

        LocalDate date;
        LocalTime requestedStart;
        try {
            date = LocalDate.parse(appointment.getAppointmentDate());
            requestedStart = LocalTime.parse(appointment.getAppointmentTime());
        } catch (Exception exception) {
            model.addAttribute("error", "Enter a valid appointment date and time.");
            loadFormData(model);
            appointment.setId(id);
            return "appointments";
        }

        String day = date.getDayOfWeek().toString().substring(0, 3);
        if (date.isBefore(LocalDate.now()) || doctor.getAvailableDays() == null
                || !doctor.getAvailableDays().toLowerCase().contains(day.toLowerCase())) {
            model.addAttribute("error", "The selected doctor is not available on that date.");
            loadFormData(model);
            appointment.setId(id);
            return "appointments";
        }

        int duration = doctor.getConsultationDuration() > 0 ? doctor.getConsultationDuration() : 30;
        boolean available = schedulingService.isTimeAvailable(doctor.getId(), date.toString(), requestedStart.toString(), duration, id);
        if (!available) {
            model.addAttribute("error", "That time is outside clinic hours, in the past, or overlaps another visit.");
            loadFormData(model);
            appointment.setId(id);
            return "appointments";
        }

        int queuePosition = 1;
        for (Appointment existing : appointmentRepository.findByDoctorIdAndAppointmentDate(doctor.getId(), date.toString())) {
            if (id.equals(existing.getId()) || "Cancelled".equalsIgnoreCase(existing.getStatus())) continue;
            if (getPriorityValue(existing.getPriority()) >= getPriorityValue(appointment.getPriority())) queuePosition++;
        }
        appointment.setId(id);
        appointment.setQueuePosition(queuePosition);
        appointment.setEstimatedWaitTime((queuePosition - 1) * duration);
        appointmentRepository.save(appointment);
        schedulingService.recalculateQueue(doctor.getId(), date.toString());
        if (!oldDoctorId.equals(doctor.getId()) || !oldDate.equals(date.toString())) {
            schedulingService.recalculateQueue(oldDoctorId, oldDate);
        }
        return "redirect:/appointments";
    }

    @PostMapping("/appointments/delete/{id}")
    @Transactional
    public String deleteAppointment(@PathVariable Long id) {
        Appointment appointment = appointmentRepository.findById(id).orElse(null);
        if (appointment == null) return "redirect:/appointments?error=missing";
        if (!medicalRecordRepository.findByAppointmentId(id).isEmpty()
                || !prescriptionRepository.findByAppointmentId(id).isEmpty()
                || !billRepository.findByAppointmentId(id).isEmpty()) {
            return "redirect:/appointments?error=linked";
        }
        schedulingService.lockDoctorSchedules(appointment.getDoctorId());
        appointmentRepository.deleteById(id);
        doctorRepository.findById(appointment.getDoctorId()).ifPresent(doctor ->
                schedulingService.recalculateQueue(doctor.getId(), appointment.getAppointmentDate()));
        return "redirect:/appointments";
    }

    private int getPriorityValue(String priority) {

        if (priority == null) {
            return 1;
        }

        if (priority.equalsIgnoreCase("Emergency")) {
            return 3;
        }

        if (priority.equalsIgnoreCase("Urgent")) {
            return 2;
        }

        return 1;
    }

    /**
     * Handle patient check-in for an appointment.
     */
    @PostMapping("/appointments/check-in/{id}")
    @Transactional
    public String checkInAppointment(@PathVariable Long id) {
        Appointment appointment = appointmentRepository.findById(id).orElse(null);
        if (appointment == null) {
            return "redirect:/appointments?error=missing";
        }

        schedulingService.lockDoctorSchedules(appointment.getDoctorId());

        // Set check-in time to now
        appointment.setCheckInTime(LocalDateTime.now());
        // Update status to Checked In if it was Scheduled
        if ("Scheduled".equalsIgnoreCase(appointment.getStatus())) {
            appointment.setStatus("Checked In");
        }

        appointmentRepository.save(appointment);

        // Recalculate queue for the doctor
        Doctor doctor = doctorRepository.findById(appointment.getDoctorId()).orElse(null);
        if (doctor != null) {
            schedulingService.recalculateQueue(doctor.getId(), appointment.getAppointmentDate());
        }

        return "redirect:/appointments";
    }

    /**
     * Start consultation for an appointment.
     */
    @PostMapping("/appointments/start-consultation/{id}")
    @Transactional
    public String startConsultation(@PathVariable Long id) {
        Appointment appointment = appointmentRepository.findById(id).orElse(null);
        if (appointment == null) {
            return "redirect:/appointments?error=missing";
        }

        schedulingService.lockDoctorSchedules(appointment.getDoctorId());

        // Set consultation start time to now
        appointment.setConsultationStartTime(LocalDateTime.now());
        // Update status to In Consultation
        appointment.setStatus("In Consultation");

        appointmentRepository.save(appointment);

        // Recalculate queue for the doctor
        Doctor doctor = doctorRepository.findById(appointment.getDoctorId()).orElse(null);
        if (doctor != null) {
            schedulingService.recalculateQueue(doctor.getId(), appointment.getAppointmentDate());
        }

        return "redirect:/appointments";
    }

    /**
     * Complete consultation for an appointment.
     */
    @PostMapping("/appointments/complete-consultation/{id}")
    @Transactional
    public String completeConsultation(@PathVariable Long id) {
        Appointment appointment = appointmentRepository.findById(id).orElse(null);
        if (appointment == null) {
            return "redirect:/appointments?error=missing";
        }

        schedulingService.lockDoctorSchedules(appointment.getDoctorId());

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

        appointmentRepository.save(appointment);

        // Recalculate queue for the doctor
        Doctor doctor = doctorRepository.findById(appointment.getDoctorId()).orElse(null);
        if (doctor != null) {
            schedulingService.recalculateQueue(doctor.getId(), appointment.getAppointmentDate());
        }

        return "redirect:/appointments";
    }

    private void loadFormData(Model model) {

        model.addAttribute(
                "appointments",
                appointmentRepository.findAll());

        model.addAttribute(
                "patients",
                patientRepository.findAll());

        model.addAttribute(
                "doctors",
                doctorRepository.findAll());
    }
}
