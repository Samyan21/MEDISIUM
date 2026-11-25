package MEDISIUM;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.validation.BindingResult;
import jakarta.validation.Valid;

@Controller
public class BillController {

    private final BillRepository billRepository;
    private final PatientRepository patientRepository;
    private final AppointmentRepository appointmentRepository;

    public BillController(
            BillRepository billRepository,
            PatientRepository patientRepository,
            AppointmentRepository appointmentRepository) {

        this.billRepository = billRepository;
        this.patientRepository = patientRepository;
        this.appointmentRepository = appointmentRepository;
    }

    @GetMapping("/billing")
    public String billing(@RequestParam(required = false) Long edit, Model model) {
        loadBillingPage(model, edit == null ? new Bill() : billRepository.findById(edit).orElseGet(Bill::new));
        return "billing";
    }

    @PostMapping("/billing/add")
    public String addBill(
            @Valid @ModelAttribute Bill bill, BindingResult bindingResult, Model model) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("error", "Enter valid non-negative charges with no more than two decimal places.");
            loadBillingPage(model, bill);
            return "billing";
        }
        String referenceError = validateReferences(bill);
        if (referenceError != null) {
            model.addAttribute("error", referenceError);
            loadBillingPage(model, bill);
            return "billing";
        }
        bill.recalculateTotal();
        billRepository.save(bill);
        return "redirect:/billing";
    }

    @PostMapping("/billing/update/{id}")
    public String updateBill(@PathVariable Long id, @Valid @ModelAttribute Bill bill,
            BindingResult bindingResult, Model model) {
        if (!billRepository.existsById(id)) {
            return "redirect:/billing?error=missing";
        }
        bill.setId(id);
        if (bindingResult.hasErrors()) {
            model.addAttribute("error", "Enter valid non-negative charges with no more than two decimal places.");
            loadBillingPage(model, bill);
            return "billing";
        }
        String referenceError = validateReferences(bill);
        if (referenceError != null) {
            model.addAttribute("error", referenceError);
            loadBillingPage(model, bill);
            return "billing";
        }
        bill.recalculateTotal();
        billRepository.save(bill);
        return "redirect:/billing";
    }

    @PostMapping("/billing/delete/{id}")
    public String deleteBill(@PathVariable Long id) {
        billRepository.deleteById(id);
        return "redirect:/billing";
    }

    private void loadBillingPage(Model model, Bill bill) {
        model.addAttribute("bills", billRepository.findAll());
        model.addAttribute("bill", bill);
        model.addAttribute("patients", patientRepository.findAll());
        model.addAttribute("appointments", appointmentRepository.findAll());
    }

    private String validateReferences(Bill bill) {
        if (!patientRepository.existsById(bill.getPatientId())) {
            return "Select a registered patient.";
        }
        Appointment appointment = appointmentRepository.findById(bill.getAppointmentId()).orElse(null);
        if (appointment == null) {
            return "Select an existing appointment.";
        }
        if (!bill.getPatientId().equals(appointment.getPatientId())) {
            return "The bill patient must match the selected appointment.";
        }
        return null;
    }
}
