package MEDISIUM.api;

import java.util.List;

import MEDISIUM.Appointment;
import MEDISIUM.AppointmentRepository;
import MEDISIUM.DepartmentRepository;
import MEDISIUM.DoctorRepository;
import MEDISIUM.PatientRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardApiController {
    private final PatientRepository patients;
    private final DoctorRepository doctors;
    private final DepartmentRepository departments;
    private final AppointmentRepository appointments;

    public DashboardApiController(PatientRepository patients, DoctorRepository doctors,
            DepartmentRepository departments, AppointmentRepository appointments) {
        this.patients = patients;
        this.doctors = doctors;
        this.departments = departments;
        this.appointments = appointments;
    }

    @GetMapping("/summary")
    public DashboardSummary summary() {
        return new DashboardSummary(
                patients.count(), doctors.count(), departments.count(), appointments.count(),
                appointments.findTop5ByOrderByAppointmentDateDescAppointmentTimeDesc());
    }

    public record DashboardSummary(long patientCount, long doctorCount, long departmentCount,
            long appointmentCount, List<Appointment> recentAppointments) {
    }
}
