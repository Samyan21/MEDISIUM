package MEDISIUM.api;

import java.net.URI;
import java.util.List;
import java.util.Objects;

import MEDISIUM.Appointment;
import MEDISIUM.AppointmentRepository;
import MEDISIUM.Bill;
import MEDISIUM.BillRepository;
import MEDISIUM.PatientRepository;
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
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@RestController
@RequestMapping("/api/billing")
public class BillApiController {
    private final BillRepository bills;
    private final PatientRepository patients;
    private final AppointmentRepository appointments;

    public BillApiController(BillRepository bills, PatientRepository patients, AppointmentRepository appointments) {
        this.bills = bills;
        this.patients = patients;
        this.appointments = appointments;
    }

    @GetMapping
    public List<Bill> list(@RequestParam(required = false) Long patientId,
            @RequestParam(required = false) Long appointmentId) {
        return bills.findAll().stream()
                .filter(bill -> patientId == null || patientId.equals(bill.getPatientId()))
                .filter(bill -> appointmentId == null || appointmentId.equals(bill.getAppointmentId()))
                .toList();
    }

    @GetMapping("/{id}")
    public Bill get(@PathVariable Long id) { return findBill(id); }

    @PostMapping
    public ResponseEntity<Bill> create(@Valid @RequestBody Bill bill) {
        bill.setId(null);
        validateReferences(bill);
        recalculate(bill);
        Bill saved = bills.save(bill);
        return ResponseEntity.created(URI.create("/api/billing/" + saved.getId())).body(saved);
    }

    @PutMapping("/{id}")
    public Bill update(@PathVariable Long id, @Valid @RequestBody Bill bill) {
        findBill(id);
        bill.setId(id);
        validateReferences(bill);
        recalculate(bill);
        return bills.save(bill);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        findBill(id);
        bills.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    private void validateReferences(Bill bill) {
        if (!patients.existsById(bill.getPatientId())) {
            throw new ResponseStatusException(BAD_REQUEST, "Patient does not exist");
        }
        Appointment appointment = appointments.findById(bill.getAppointmentId())
                .orElseThrow(() -> new ResponseStatusException(BAD_REQUEST, "Appointment does not exist"));
        if (!Objects.equals(appointment.getPatientId(), bill.getPatientId())) {
            throw new ResponseStatusException(BAD_REQUEST, "Bill patient must match the appointment patient");
        }
    }

    private void recalculate(Bill bill) {
        bill.recalculateTotal();
    }

    private Bill findBill(Long id) {
        return bills.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Bill not found"));
    }
}
