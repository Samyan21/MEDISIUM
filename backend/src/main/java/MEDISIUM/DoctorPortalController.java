package MEDISIUM;

import java.security.Principal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;

@Controller
public class DoctorPortalController {
    private final PortalProfileService profiles;
    private final AppointmentRepository appointments;
    private final MedicalRecordRepository records;
    private final PrescriptionRepository prescriptions;
    private final SchedulingService scheduling;

    public DoctorPortalController(PortalProfileService profiles, AppointmentRepository appointments,
            MedicalRecordRepository records, PrescriptionRepository prescriptions, SchedulingService scheduling) {
        this.profiles = profiles;
        this.appointments = appointments;
        this.records = records;
        this.prescriptions = prescriptions;
        this.scheduling = scheduling;
    }

    @GetMapping("/doctor/home")
    public String home(Principal principal, Model model) {
        Doctor doctor = profiles.doctorFor(principal.getName()).orElse(null);
        model.addAttribute("doctorLinked", doctor != null);
        model.addAttribute("doctorUsername", principal.getName());
        model.addAttribute("today", LocalDate.now().toString());
        if (doctor == null) {
            model.addAttribute("doctorName", "Doctor");
            model.addAttribute("assignedAppointments", List.of());
            model.addAttribute("medicalRecords", List.of());
            model.addAttribute("prescriptions", List.of());
            return "doctor-home";
        }

        String today = LocalDate.now().toString();
        List<Appointment> assigned = appointments.findByDoctorId(doctor.getId()).stream()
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
        model.addAttribute("doctorName", doctor.getName());
        model.addAttribute("assignedAppointments", assigned);
        model.addAttribute("medicalRecords", records.findByDoctorId(doctor.getId()));
        model.addAttribute("prescriptions", prescriptions.findByDoctorId(doctor.getId()));
        return "doctor-home";
    }

    @PostMapping("/doctor/appointments/{id}/start")
    @Transactional
    public String start(Principal principal, @PathVariable Long id) {
        Doctor doctor = profiles.doctorFor(principal.getName()).orElse(null);
        Appointment appointment = ownedAppointment(doctor, id);
        if (appointment == null || !"Checked In".equalsIgnoreCase(appointment.getStatus())
                || appointment.getCheckInTime() == null) {
            return "redirect:/doctor/home?error=appointment";
        }
        scheduling.lockDoctorSchedules(doctor.getId());
        appointment.setConsultationStartTime(LocalDateTime.now());
        appointment.setStatus("In Consultation");
        appointments.save(appointment);
        scheduling.recalculateQueue(doctor.getId(), appointment.getAppointmentDate());
        return "redirect:/doctor/home?notice=started";
    }

    @PostMapping("/doctor/appointments/{id}/complete")
    @Transactional
    public String complete(Principal principal, @PathVariable Long id) {
        Doctor doctor = profiles.doctorFor(principal.getName()).orElse(null);
        Appointment appointment = ownedAppointment(doctor, id);
        if (appointment == null || !"In Consultation".equalsIgnoreCase(appointment.getStatus())
                || appointment.getConsultationStartTime() == null) {
            return "redirect:/doctor/home?error=appointment";
        }
        scheduling.lockDoctorSchedules(doctor.getId());
        LocalDateTime endedAt = LocalDateTime.now();
        appointment.setConsultationEndTime(endedAt);
        appointment.setActualConsultationDuration(Math.max(1,
                (int) Duration.between(appointment.getConsultationStartTime(), endedAt).toMinutes()));
        appointment.setStatus("Completed");
        appointments.save(appointment);
        scheduling.recalculateQueue(doctor.getId(), appointment.getAppointmentDate());
        return "redirect:/doctor/home?notice=completed";
    }

    private Appointment ownedAppointment(Doctor doctor, Long id) {
        if (doctor == null) return null;
        return appointments.findById(id)
                .filter(appointment -> doctor.getId().equals(appointment.getDoctorId()))
                .orElse(null);
    }

    private boolean isTerminal(String status) {
        return "Completed".equalsIgnoreCase(status) || "Cancelled".equalsIgnoreCase(status)
                || "No-show".equalsIgnoreCase(status) || "No show".equalsIgnoreCase(status);
    }
}
