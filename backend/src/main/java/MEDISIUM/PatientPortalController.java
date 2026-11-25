package MEDISIUM;

import java.security.Principal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class PatientPortalController {

    private final PortalProfileService profiles;
    private final DoctorRepository doctorRepository;
    private final AppointmentRepository appointmentRepository;
    private final MedicalRecordRepository medicalRecordRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final BillRepository billRepository;
    private final SchedulingService schedulingService;
    private final DepartmentRepository departmentRepository;

    public PatientPortalController(PortalProfileService profiles, DoctorRepository doctorRepository,
            AppointmentRepository appointmentRepository,
            MedicalRecordRepository medicalRecordRepository, PrescriptionRepository prescriptionRepository,
            BillRepository billRepository, SchedulingService schedulingService,
            DepartmentRepository departmentRepository) {
        this.profiles = profiles;
        this.doctorRepository = doctorRepository;
        this.appointmentRepository = appointmentRepository;
        this.medicalRecordRepository = medicalRecordRepository;
        this.prescriptionRepository = prescriptionRepository;
        this.billRepository = billRepository;
        this.schedulingService = schedulingService;
        this.departmentRepository = departmentRepository;
    }

    @GetMapping("/patient/home")
    public String home(Principal principal, Model model,
            @RequestParam(required = false) String appointmentError,
            @RequestParam(required = false) String notice) {
        model.addAttribute("patientUsername", principal.getName());
        model.addAttribute("today", LocalDate.now().toString());
        model.addAttribute("doctors", doctorRepository.findAll().stream()
                .filter(doctor -> "Available".equalsIgnoreCase(doctor.getStatus()))
                .sorted(Comparator.comparing(
                        (Doctor doctor) -> doctor.getName(),
                        Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .toList());
        if (appointmentError != null) {
            model.addAttribute("appointmentError", switch (appointmentError) {
                case "slot" -> "That appointment time is unavailable. Choose another slot.";
                case "window" -> "Check-in opens 60 minutes before the appointment and closes at the end of the slot.";
                case "linked" -> "Your account is not linked to one patient profile yet. Ask hospital staff to match your account email to your patient record.";
                case "closed" -> "Only future appointments that have not been checked in can be changed.";
                default -> "Please review the appointment details and try again.";
            });
        }
        if (notice != null) {
            model.addAttribute("notice", switch (notice) {
                case "booked" -> "Your appointment is booked.";
                case "cancelled" -> "Your appointment was cancelled.";
                case "rescheduled" -> "Your appointment was rescheduled.";
                case "checked-in" -> "You are checked in. Your queue position will update on this page.";
                default -> "Appointment updated.";
            });
        }

        Patient patient = profiles.patientFor(principal.getName()).orElse(null);
        model.addAttribute("patientLinked", patient != null);
        if (patient == null) {
            model.addAttribute("upcomingAppointments", List.of());
            model.addAttribute("medicalRecords", List.of());
            model.addAttribute("prescriptions", List.of());
            model.addAttribute("doctorNames", java.util.Map.of());
            return "patient-home";
        }

        String today = LocalDate.now().toString();
        List<Appointment> upcoming = appointmentRepository.findByPatientId(patient.getId()).stream()
                .filter(appointment -> appointment.getAppointmentDate() != null
                        && appointment.getAppointmentDate().compareTo(today) >= 0)
                .filter(appointment -> !isTerminal(appointment.getStatus()))
                .sorted(Comparator.comparing(
                        (Appointment appointment) -> appointment.getAppointmentDate(),
                        Comparator.nullsLast((left, right) -> left.compareTo(right)))
                        .thenComparing(
                                appointment -> appointment.getAppointmentTime(),
                                Comparator.nullsLast((left, right) -> left.compareTo(right))))
                .toList();
        model.addAttribute("upcomingAppointments", upcoming);
        model.addAttribute("medicalRecords", medicalRecordRepository.findByPatientId(patient.getId()));
        model.addAttribute("prescriptions", prescriptionRepository.findByPatientId(patient.getId()));
        model.addAttribute("doctorNames", doctorRepository.findAll().stream()
                .collect(java.util.stream.Collectors.toMap(
                        doctor -> doctor.getId(),
                        doctor -> doctor.getName(),
                        (a, b) -> a)));
        return "patient-home";
    }

    @PostMapping("/patient/appointments")
    @Transactional
    public String book(Principal principal, @RequestParam Long doctorId, @RequestParam String appointmentDate,
            @RequestParam String appointmentTime, @RequestParam String reason) {
        Patient patient = profiles.patientFor(principal.getName()).orElse(null);
        if (patient == null) return "redirect:/patient/home?appointmentError=linked";
        if (reason == null || reason.isBlank() || reason.length() > 250) {
            return "redirect:/patient/home?appointmentError=slot";
        }
        Doctor doctor = doctorRepository.findById(doctorId).orElse(null);
        if (doctor == null || !isValidSlot(doctor, appointmentDate, appointmentTime)) {
            return "redirect:/patient/home?appointmentError=slot";
        }
        schedulingService.lockDoctorSchedules(doctorId);
        int duration = consultationDuration(doctor);
        if (!schedulingService.isTimeAvailable(doctorId, appointmentDate, appointmentTime, duration)) {
            return "redirect:/patient/home?appointmentError=slot";
        }
        Appointment appointment = new Appointment(patient.getId(), doctorId, appointmentDate, appointmentTime,
                reason.trim(), "Scheduled", "Normal");
        appointmentRepository.save(appointment);
        schedulingService.recalculateQueue(doctorId, appointmentDate);
        return "redirect:/patient/home?notice=booked";
    }

    @PostMapping("/patient/appointments/{id}/cancel")
    @Transactional
    public String cancel(Principal principal, @PathVariable Long id) {
        Patient patient = profiles.patientFor(principal.getName()).orElse(null);
        Appointment appointment = ownedAppointment(patient, id);
        if (appointment == null) return "redirect:/patient/home?appointmentError=linked";
        if (!"Scheduled".equalsIgnoreCase(appointment.getStatus()) || appointment.getCheckInTime() != null) {
            return "redirect:/patient/home?appointmentError=closed";
        }
        schedulingService.lockDoctorSchedules(appointment.getDoctorId());
        appointment.setStatus("Cancelled");
        appointmentRepository.save(appointment);
        schedulingService.recalculateQueue(appointment.getDoctorId(), appointment.getAppointmentDate());
        return "redirect:/patient/home?notice=cancelled";
    }

    @PostMapping("/patient/appointments/{id}/reschedule")
    @Transactional
    public String reschedule(Principal principal, @PathVariable Long id, @RequestParam Long doctorId,
            @RequestParam String appointmentDate, @RequestParam String appointmentTime) {
        Patient patient = profiles.patientFor(principal.getName()).orElse(null);
        Appointment appointment = ownedAppointment(patient, id);
        if (appointment == null) return "redirect:/patient/home?appointmentError=linked";
        if (!"Scheduled".equalsIgnoreCase(appointment.getStatus()) || appointment.getCheckInTime() != null) {
            return "redirect:/patient/home?appointmentError=closed";
        }
        Doctor doctor = doctorRepository.findById(doctorId).orElse(null);
        if (doctor == null || !isValidSlot(doctor, appointmentDate, appointmentTime)) {
            return "redirect:/patient/home?appointmentError=slot";
        }
        Long oldDoctorId = appointment.getDoctorId();
        String oldDate = appointment.getAppointmentDate();
        schedulingService.lockDoctorSchedules(oldDoctorId, doctorId);
        int duration = consultationDuration(doctor);
        if (!schedulingService.isTimeAvailable(doctorId, appointmentDate, appointmentTime, duration, id)) {
            return "redirect:/patient/home?appointmentError=slot";
        }
        appointment.setDoctorId(doctorId);
        appointment.setAppointmentDate(appointmentDate);
        appointment.setAppointmentTime(appointmentTime);
        appointmentRepository.save(appointment);
        schedulingService.recalculateQueue(doctorId, appointmentDate);
        if (!oldDoctorId.equals(doctorId) || !oldDate.equals(appointmentDate)) {
            schedulingService.recalculateQueue(oldDoctorId, oldDate);
        }
        return "redirect:/patient/home?notice=rescheduled";
    }

    @PostMapping("/patient/appointments/{id}/check-in")
    @Transactional
    public String checkIn(Principal principal, @PathVariable Long id) {
        Patient patient = profiles.patientFor(principal.getName()).orElse(null);
        Appointment appointment = ownedAppointment(patient, id);
        if (appointment == null) return "redirect:/patient/home?appointmentError=linked";
        if (!"Scheduled".equalsIgnoreCase(appointment.getStatus()) || appointment.getCheckInTime() != null) {
            return "redirect:/patient/home?appointmentError=closed";
        }
        Doctor doctor = doctorRepository.findById(appointment.getDoctorId()).orElse(null);
        if (doctor == null) return "redirect:/patient/home?appointmentError=slot";
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime startsAt = LocalDate.parse(appointment.getAppointmentDate())
                .atTime(LocalTime.parse(appointment.getAppointmentTime()));
        LocalDateTime opensAt = startsAt.minusMinutes(60);
        LocalDateTime closesAt = startsAt.plusMinutes(consultationDuration(doctor));
        if (!LocalDate.now().equals(startsAt.toLocalDate()) || now.isBefore(opensAt) || now.isAfter(closesAt)) {
            return "redirect:/patient/home?appointmentError=window";
        }
        schedulingService.lockDoctorSchedules(appointment.getDoctorId());
        appointment.setCheckInTime(now);
        appointment.setStatus("Checked In");
        appointmentRepository.save(appointment);
        schedulingService.recalculateQueue(appointment.getDoctorId(), appointment.getAppointmentDate());
        return "redirect:/patient/home?notice=checked-in";
    }

    private Appointment ownedAppointment(Patient patient, Long id) {
        if (patient == null) return null;
        return appointmentRepository.findById(id)
                .filter(appointment -> patient.getId().equals(appointment.getPatientId()))
                .orElse(null);
    }

    private boolean isValidSlot(Doctor doctor, String dateValue, String timeValue) {
        try {
            LocalDate date = LocalDate.parse(dateValue);
            LocalTime.parse(timeValue);
            if (date.isBefore(LocalDate.now()) || !"Available".equalsIgnoreCase(doctor.getStatus())) return false;
            DayOfWeek dayOfWeek = date.getDayOfWeek();
            String day = dayOfWeek.name().substring(0, 3).toLowerCase(Locale.ROOT);
            String availableDays = doctor.getAvailableDays();
            return availableDays != null && availableDays.toLowerCase(Locale.ROOT).contains(day);
        } catch (RuntimeException invalidDateOrTime) {
            return false;
        }
    }

    private int consultationDuration(Doctor doctor) {
        return doctor.getConsultationDuration() > 0 ? doctor.getConsultationDuration() : 30;
    }

    private boolean isTerminal(String status) {
        return "Completed".equalsIgnoreCase(status) || "Cancelled".equalsIgnoreCase(status)
                || "No-show".equalsIgnoreCase(status) || "No show".equalsIgnoreCase(status);
    }

    @GetMapping("/patient/doctors")
    public String doctors(Principal principal, Model model) {
        model.addAttribute("patientUsername", principal.getName());
        model.addAttribute("doctors", doctorRepository.findAll().stream()
                .filter(doctor -> "Available".equalsIgnoreCase(doctor.getStatus()))
                .sorted(Comparator.comparing(
                        (Doctor doctor) -> doctor.getName(),
                        Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .toList());
        model.addAttribute("departments", departmentRepository.findAll());
        return "patient-doctors";
    }

    @GetMapping("/patient/departments")
    public String departments(Principal principal, Model model) {
        model.addAttribute("patientUsername", principal.getName());
        model.addAttribute("departments", departmentRepository.findAll());
        return "patient-departments";
    }

    @GetMapping("/patient/billing")
    public String billing(Principal principal, Model model) {
        Patient patient = profiles.patientFor(principal.getName()).orElse(null);
        model.addAttribute("patientUsername", principal.getName());
        model.addAttribute("patientLinked", patient != null);
        if (patient != null) {
            model.addAttribute("bills", billRepository.findByPatientId(patient.getId()));
        } else {
            model.addAttribute("bills", List.of());
        }
        return "patient-billing";
    }
}
