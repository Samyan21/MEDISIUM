package MEDISIUM;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SchedulingServiceTests {
    private AppointmentRepository appointments;
    private DoctorRepository doctors;
    private SchedulingService scheduling;

    @BeforeEach
    void setUp() {
        appointments = mock(AppointmentRepository.class);
        doctors = mock(DoctorRepository.class);
        scheduling = new SchedulingService(appointments, doctors);
        when(appointments.findTop20ByDoctorIdAndStatusIgnoreCaseOrderByAppointmentDateDescAppointmentTimeDesc(
                7L, "Completed")).thenReturn(List.of());
        when(doctors.findById(7L)).thenReturn(Optional.of(new Doctor("Test Doctor", "Care", "9000000000",
                "doctor@example.invalid", "General", "Mon,Tue,Wed,Thu,Fri,Sat,Sun", 30, "Available")));
    }

    @Test
    void onlyCheckedInAppointmentsForTodayReceiveQueuePositions() {
        String today = LocalDate.now().toString();
        Appointment normal = appointment(1L, "10:00", "Normal", "Checked In", today);
        Appointment emergency = appointment(2L, "12:00", "Emergency", "Checked In", today);
        Appointment urgent = appointment(3L, "09:00", "Urgent", "Checked In", today);
        Appointment scheduled = appointment(4L, "08:45", "Emergency", "Scheduled", today);
        scheduled.setQueuePosition(9);
        scheduled.setEstimatedWaitTime(90);
        Appointment cancelled = appointment(5L, "08:45", "Emergency", "Cancelled", today);
        cancelled.setQueuePosition(1);
        cancelled.setEstimatedWaitTime(0);
        Appointment future = appointment(6L, "08:30", "Emergency", "Checked In", LocalDate.now().plusDays(1).toString());
        future.setQueuePosition(2);
        future.setEstimatedWaitTime(30);

        when(appointments.findByDoctorIdAndAppointmentDate(7L, today))
                .thenReturn(List.of(normal, emergency, urgent, scheduled, cancelled));

        scheduling.recalculateQueue(7L, today);

        verify(appointments).saveAll(org.mockito.ArgumentMatchers.<Iterable<Appointment>>any());
        assertEquals(1, emergency.getQueuePosition());
        assertEquals(0, emergency.getEstimatedWaitTime());
        assertEquals(2, urgent.getQueuePosition());
        assertEquals(30, urgent.getEstimatedWaitTime());
        assertEquals(3, normal.getQueuePosition());
        assertEquals(60, normal.getEstimatedWaitTime());
        assertNull(scheduled.getQueuePosition());
        assertNull(scheduled.getEstimatedWaitTime());
        assertNull(cancelled.getQueuePosition());
        assertNull(cancelled.getEstimatedWaitTime());
        String futureDate = LocalDate.now().plusDays(1).toString();
        when(appointments.findByDoctorIdAndAppointmentDate(7L, futureDate)).thenReturn(List.of(future));
        scheduling.recalculateQueue(7L, futureDate);
        assertNull(future.getQueuePosition());
        assertNull(future.getEstimatedWaitTime());
    }

    @Test
    void activeConsultationStaysFirstAndOnlyItsRemainingTimeIsAdded() {
        String today = LocalDate.now().toString();
        Appointment inConsultation = appointment(1L, "09:00", "Normal", "In Consultation", today);
        inConsultation.setCheckInTime(LocalDateTime.now().minusMinutes(40));
        inConsultation.setConsultationStartTime(LocalDateTime.now().minusMinutes(10));
        Appointment emergency = appointment(2L, "10:00", "Emergency", "Checked In", today);
        emergency.setCheckInTime(LocalDateTime.now());
        Appointment normal = appointment(3L, "10:30", "Normal", "Checked In", today);
        normal.setCheckInTime(LocalDateTime.now().plusSeconds(1));
        when(appointments.findByDoctorIdAndAppointmentDate(7L, today))
                .thenReturn(List.of(emergency, normal, inConsultation));

        scheduling.recalculateQueue(7L, today);

        assertEquals(1, inConsultation.getQueuePosition());
        assertEquals(0, inConsultation.getEstimatedWaitTime());
        assertEquals(2, emergency.getQueuePosition());
        assertEquals(20, emergency.getEstimatedWaitTime());
        assertEquals(3, normal.getQueuePosition());
        assertEquals(50, normal.getEstimatedWaitTime());
    }

    @Test
    void adjacentSlotsAreAvailableButOverlappingSlotsAreNot() {
        LocalDate futureDate = LocalDate.now().plusDays(3);
        Appointment existing = appointment(11L, "10:00", "Normal", "Scheduled", futureDate.toString());
        when(appointments.findByDoctorIdAndAppointmentDate(7L, futureDate.toString()))
                .thenReturn(List.of(existing));

        org.junit.jupiter.api.Assertions.assertTrue(
                scheduling.isTimeAvailable(7L, futureDate.toString(), "10:30", 30));
        org.junit.jupiter.api.Assertions.assertFalse(
                scheduling.isTimeAvailable(7L, futureDate.toString(), "10:15", 30));
    }

    private Appointment appointment(Long id, String time, String priority, String status, String date) {
        Appointment appointment = new Appointment(15L, 7L, date, time, "Scheduling test", status, priority);
        appointment.setId(id);
        if ("Checked In".equals(status)) {
            appointment.setCheckInTime(LocalDateTime.of(LocalDate.now(), LocalTime.parse(time)));
        }
        return appointment;
    }
}
