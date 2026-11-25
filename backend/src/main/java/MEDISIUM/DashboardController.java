package MEDISIUM;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class DashboardController {

    private final PatientRepository patientRepository;
    private final DoctorRepository doctorRepository;
    private final AppointmentRepository appointmentRepository;
    private final DepartmentRepository departmentRepository;
    private final AmbulanceRequestRepository ambulanceRequestRepository;

    public DashboardController(
            PatientRepository patientRepository,
            DoctorRepository doctorRepository,
            AppointmentRepository appointmentRepository,
            DepartmentRepository departmentRepository,
            AmbulanceRequestRepository ambulanceRequestRepository) {

        this.patientRepository = patientRepository;
        this.doctorRepository = doctorRepository;
        this.appointmentRepository = appointmentRepository;
        this.departmentRepository = departmentRepository;
        this.ambulanceRequestRepository = ambulanceRequestRepository;
    }

    @GetMapping("/dashboard")
    public String dashboard(Model model) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean isPatient = auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_PATIENT".equals(a.getAuthority()));

        // Redirect patients to their portal
        if (isPatient) {
            return "redirect:/patient/home";
        }

        // Staff dashboard
        model.addAttribute(
                "patientCount",
                patientRepository.count());

        model.addAttribute(
                "doctorCount",
                doctorRepository.count());

        model.addAttribute(
                "appointmentCount",
                appointmentRepository.count());

        model.addAttribute(
                "departmentCount",
                departmentRepository.count());

        model.addAttribute(
                "ambulanceRequestCount",
                ambulanceRequestRepository.count());

        model.addAttribute(
                "recentAppointments",
                appointmentRepository.findTop5ByOrderByAppointmentDateDescAppointmentTimeDesc());

        return "dashboard";
    }
}
