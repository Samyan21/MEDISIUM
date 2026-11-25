package MEDISIUM;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AppointmentRepository extends JpaRepository<Appointment, Long> {

    List<Appointment> findByDoctorIdAndAppointmentDate(
            Long doctorId,
            String appointmentDate);

    List<Appointment> findByPatientId(Long patientId);

    List<Appointment> findByPatientIdAndAppointmentDateAfter(Long patientId, String appointmentDate);

    List<Appointment> findByDoctorId(Long doctorId);

    List<Appointment> findTop20ByDoctorIdAndStatusIgnoreCaseOrderByAppointmentDateDescAppointmentTimeDesc(
            Long doctorId, String status);

    List<Appointment> findTop5ByOrderByAppointmentDateDescAppointmentTimeDesc();
}
