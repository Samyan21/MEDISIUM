package MEDISIUM;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class PatientController {

    private final PatientRepository patientRepository;
    private final AppointmentRepository appointmentRepository;
    private final MedicalRecordRepository medicalRecordRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final BillRepository billRepository;

    public PatientController(PatientRepository patientRepository, AppointmentRepository appointmentRepository,
            MedicalRecordRepository medicalRecordRepository, PrescriptionRepository prescriptionRepository,
            BillRepository billRepository) {
        this.patientRepository = patientRepository;
        this.appointmentRepository = appointmentRepository;
        this.medicalRecordRepository = medicalRecordRepository;
        this.prescriptionRepository = prescriptionRepository;
        this.billRepository = billRepository;
    }

    @GetMapping("/patients")
    public String patients(@RequestParam(required = false) Long edit,
            @RequestParam(required = false) String error, Model model) {
        model.addAttribute("patients", patientRepository.findAll());
        if ("linked".equals(error)) {
            model.addAttribute("errorMessage", "This patient has linked appointments or records and cannot be deleted.");
        }
        Patient patient = edit == null
                ? new Patient()
                : patientRepository.findById(edit).orElseGet(Patient::new);
        model.addAttribute("patient", patient);

        return "patients";
    }

    @PostMapping("/patients/add")
    public String addPatient(@ModelAttribute Patient patient) {
        patientRepository.save(patient);

        return "redirect:/patients";
    }

    @PostMapping("/patients/update/{id}")
    public String updatePatient(@PathVariable Long id, @ModelAttribute Patient patient) {
        if (patientRepository.existsById(id)) {
            patient.setId(id);
            patientRepository.save(patient);
        }
        return "redirect:/patients";
    }

    @PostMapping("/patients/delete/{id}")
    public String deletePatient(@PathVariable Long id) {
        if (!patientRepository.existsById(id)) {
            return "redirect:/patients";
        }
        if (!appointmentRepository.findByPatientId(id).isEmpty()
                || !medicalRecordRepository.findByPatientId(id).isEmpty()
                || !prescriptionRepository.findByPatientId(id).isEmpty()
                || !billRepository.findByPatientId(id).isEmpty()) {
            return "redirect:/patients?error=linked";
        }
        patientRepository.deleteById(id);
        return "redirect:/patients";
    }
}
