package MEDISIUM;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class MedicalRecordController {

    private final MedicalRecordRepository medicalRecordRepository;
    private final PatientRepository patientRepository;
    private final DoctorRepository doctorRepository;
    private final AppointmentRepository appointmentRepository;

    public MedicalRecordController(
            MedicalRecordRepository medicalRecordRepository,
            PatientRepository patientRepository,
            DoctorRepository doctorRepository,
            AppointmentRepository appointmentRepository) {

        this.medicalRecordRepository = medicalRecordRepository;
        this.patientRepository = patientRepository;
        this.doctorRepository = doctorRepository;
        this.appointmentRepository = appointmentRepository;
    }

    @GetMapping("/medical-records")
    public String medicalRecords(@RequestParam(required = false) Long edit, Model model) {

        model.addAttribute(
                "medicalRecords",
                medicalRecordRepository.findAll());

        model.addAttribute(
                "medicalRecord",
                edit == null ? new MedicalRecord()
                        : medicalRecordRepository.findById(edit).orElseGet(MedicalRecord::new));

        model.addAttribute(
                "patients",
                patientRepository.findAll());

        model.addAttribute(
                "doctors",
                doctorRepository.findAll());

        model.addAttribute(
                "appointments",
                appointmentRepository.findAll());

        return "records";
    }

    @PostMapping("/medical-records/add")
    public String addMedicalRecord(
            @ModelAttribute MedicalRecord medicalRecord) {

        medicalRecordRepository.save(
                medicalRecord);

        return "redirect:/medical-records";
    }

    @PostMapping("/medical-records/update/{id}")
    public String updateMedicalRecord(@PathVariable Long id, @ModelAttribute MedicalRecord medicalRecord) {
        if (medicalRecordRepository.existsById(id)) {
            medicalRecord.setId(id);
            medicalRecordRepository.save(medicalRecord);
        }
        return "redirect:/medical-records";
    }

    @PostMapping("/medical-records/delete/{id}")
    public String deleteMedicalRecord(@PathVariable Long id) {
        medicalRecordRepository.deleteById(id);
        return "redirect:/medical-records";
    }
}
