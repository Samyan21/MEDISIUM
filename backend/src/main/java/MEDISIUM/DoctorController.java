package MEDISIUM;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import jakarta.validation.Valid;

@Controller
public class DoctorController {

    private final DoctorRepository doctorRepository;
    private final AppointmentRepository appointmentRepository;
    private final MedicalRecordRepository medicalRecordRepository;
    private final PrescriptionRepository prescriptionRepository;

    public DoctorController(DoctorRepository doctorRepository, AppointmentRepository appointmentRepository,
            MedicalRecordRepository medicalRecordRepository, PrescriptionRepository prescriptionRepository) {
        this.doctorRepository = doctorRepository;
        this.appointmentRepository = appointmentRepository;
        this.medicalRecordRepository = medicalRecordRepository;
        this.prescriptionRepository = prescriptionRepository;
    }

    @GetMapping("/doctors")
    public String doctors(@RequestParam(required = false) Long edit,
            @RequestParam(required = false) String error, Model model) {
        if ("linked".equals(error)) {
            model.addAttribute("errorMessage", "This doctor has linked appointments or clinical records and cannot be deleted.");
        }
        Doctor doctor = edit == null
                ? new Doctor()
                : doctorRepository.findById(edit).orElseGet(Doctor::new);
        return showDoctors(doctor, model);
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPTIONIST', 'HOSPITAL')")
    @PostMapping("/doctors/add")
    public String addDoctor(@Valid @ModelAttribute Doctor doctor, BindingResult bindingResult, Model model) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("validationError", true);
            return showDoctors(doctor, model);
        }
        doctorRepository.save(doctor);

        return "redirect:/doctors";
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPTIONIST', 'HOSPITAL')")
    @PostMapping("/doctors/update/{id}")
    public String updateDoctor(@PathVariable Long id, @Valid @ModelAttribute Doctor doctor,
            BindingResult bindingResult, Model model) {
        if (doctorRepository.existsById(id)) {
            if (bindingResult.hasErrors()) {
                doctor.setId(id);
                model.addAttribute("validationError", true);
                return showDoctors(doctor, model);
            }
            doctor.setId(id);
            doctorRepository.save(doctor);
        }
        return "redirect:/doctors";
    }

    private String showDoctors(Doctor doctor, Model model) {
        model.addAttribute("doctors", doctorRepository.findAll());
        model.addAttribute("doctor", doctor);
        return "doctors";
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPTIONIST', 'HOSPITAL')")
    @PostMapping("/doctors/delete/{id}")
    public String deleteDoctor(@PathVariable Long id) {
        if (!doctorRepository.existsById(id)) {
            return "redirect:/doctors";
        }
        if (!appointmentRepository.findByDoctorId(id).isEmpty()
                || !medicalRecordRepository.findByDoctorId(id).isEmpty()
                || !prescriptionRepository.findByDoctorId(id).isEmpty()) {
            return "redirect:/doctors?error=linked";
        }
        doctorRepository.deleteById(id);
        return "redirect:/doctors";
    }
}
