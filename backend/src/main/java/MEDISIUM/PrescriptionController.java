package MEDISIUM;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class PrescriptionController {

    private final PrescriptionRepository prescriptionRepository;
    private final PatientRepository patientRepository;
    private final DoctorRepository doctorRepository;
    private final AppointmentRepository appointmentRepository;

    public PrescriptionController(
            PrescriptionRepository prescriptionRepository,
            PatientRepository patientRepository,
            DoctorRepository doctorRepository,
            AppointmentRepository appointmentRepository) {

        this.prescriptionRepository = prescriptionRepository;
        this.patientRepository = patientRepository;
        this.doctorRepository = doctorRepository;
        this.appointmentRepository = appointmentRepository;
    }

    @GetMapping("/prescriptions")
    public String prescriptions(@RequestParam(required = false) Long edit, Model model) {

        model.addAttribute(
                "prescriptions",
                prescriptionRepository.findAll());

        model.addAttribute(
                "prescription",
                edit == null ? new Prescription()
                        : prescriptionRepository.findById(edit).orElseGet(Prescription::new));

        model.addAttribute(
                "patients",
                patientRepository.findAll());

        model.addAttribute(
                "doctors",
                doctorRepository.findAll());

        model.addAttribute(
                "appointments",
                appointmentRepository.findAll());

        return "prescriptions";
    }

    @PostMapping("/prescriptions/add")
    public String addPrescription(
            @ModelAttribute Prescription prescription) {

        prescriptionRepository.save(
                prescription);

        return "redirect:/prescriptions";
    }

    @PostMapping("/prescriptions/update/{id}")
    public String updatePrescription(@PathVariable Long id, @ModelAttribute Prescription prescription) {
        if (prescriptionRepository.existsById(id)) {
            prescription.setId(id);
            prescriptionRepository.save(prescription);
        }
        return "redirect:/prescriptions";
    }

    @PostMapping("/prescriptions/delete/{id}")
    public String deletePrescription(@PathVariable Long id) {
        prescriptionRepository.deleteById(id);
        return "redirect:/prescriptions";
    }
}
