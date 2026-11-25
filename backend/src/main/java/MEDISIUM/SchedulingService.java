package MEDISIUM;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SchedulingService {

    private static final int DEFAULT_CONSULTATION_MINUTES = 30;
    private static final int MIN_HISTORY_SAMPLES = 3;

    private final AppointmentRepository appointmentRepository;
    private final DoctorRepository doctorRepository;

    public SchedulingService(AppointmentRepository appointmentRepository, DoctorRepository doctorRepository) {
        this.appointmentRepository = appointmentRepository;
        this.doctorRepository = doctorRepository;
    }

    /** Locks a doctor's schedule row for the duration of the caller's transaction. */
    @Transactional
    public void lockDoctorSchedules(Long... doctorIds) {
        Arrays.stream(doctorIds)
                .filter(id -> id != null)
                .distinct()
                .sorted()
                .forEach(id -> doctorRepository.findByIdForUpdate(id)
                        .orElseThrow(() -> new IllegalArgumentException("Doctor not found: " + id)));
    }

    public boolean isTimeAvailable(Long doctorId, String appointmentDate, String appointmentTime, int duration) {
        return isTimeAvailable(doctorId, appointmentDate, appointmentTime, duration, null);
    }

    public boolean isTimeAvailable(Long doctorId, String appointmentDate, String appointmentTime,
            int duration, Long excludedAppointmentId) {
        List<Appointment> appointments = appointmentRepository
                .findByDoctorIdAndAppointmentDate(doctorId, appointmentDate);
        LocalTime requestedStart = LocalTime.parse(appointmentTime);
        LocalTime requestedEnd = requestedStart.plusMinutes(duration);
        if (duration <= 0 || requestedStart.isBefore(LocalTime.of(9, 0))
                || requestedEnd.isAfter(LocalTime.of(17, 0))) {
            return false;
        }

        LocalDate requestedDate = LocalDate.parse(appointmentDate);
        if (requestedDate.isBefore(LocalDate.now())
                || (requestedDate.equals(LocalDate.now()) && requestedStart.isBefore(LocalTime.now()))) {
            return false;
        }

        for (Appointment appointment : appointments) {
            if (excludedAppointmentId != null && excludedAppointmentId.equals(appointment.getId())) {
                continue;
            }
            if ("Cancelled".equalsIgnoreCase(appointment.getStatus())) {
                continue;
            }

            LocalTime existingStart = LocalTime.parse(appointment.getAppointmentTime());
            LocalTime existingEnd = existingStart.plusMinutes(duration);
            if (requestedStart.isBefore(existingEnd) && requestedEnd.isAfter(existingStart)) {
                return false;
            }
        }
        return true;
    }

    public List<LocalTime> findAvailableSlots(Long doctorId, String appointmentDate, int duration) {
        LocalDate date = LocalDate.parse(appointmentDate);
        LocalTime start = LocalTime.of(9, 0);
        LocalTime end = LocalTime.of(17, 0);
        LocalTime current = start;
        List<LocalTime> slots = new ArrayList<>();

        if (date.equals(LocalDate.now()) && LocalTime.now().isAfter(start)) {
            long elapsed = Duration.between(start, LocalTime.now()).toMinutes();
            long intervals = (elapsed + duration - 1) / duration;
            current = start.plusMinutes(intervals * duration);
        }

        while (!current.plusMinutes(duration).isAfter(end)) {
            if (isTimeAvailable(doctorId, appointmentDate, current.toString(), duration)) {
                slots.add(current);
            }
            current = current.plusMinutes(duration);
        }
        return slots;
    }

    public LocalTime findBestAvailableSlot(Long doctorId, String appointmentDate, int duration) {
        List<LocalTime> slots = findAvailableSlots(doctorId, appointmentDate, duration);
        return slots.isEmpty() ? null : slots.get(0);
    }

    /**
     * Rebuild the live queue from today's checked-in patients only. Future bookings are
     * not assigned a queue position. A consultation already in progress stays at the
     * head of the queue; waiting patients are sorted by urgency, check-in time, slot,
     * and id so that ties are stable.
     */
    @Transactional
    public void recalculateQueue(Long doctorId, String appointmentDate) {
        List<Appointment> dayAppointments = new ArrayList<>(
                appointmentRepository.findByDoctorIdAndAppointmentDate(doctorId, appointmentDate));
        LocalDate queueDate = LocalDate.parse(appointmentDate);
        List<Appointment> active = new ArrayList<>();

        for (Appointment appointment : dayAppointments) {
            if (queueDate.equals(LocalDate.now()) && isActiveQueueAppointment(appointment)) {
                active.add(appointment);
            } else {
                appointment.setQueuePosition(null);
                appointment.setEstimatedWaitTime(null);
            }
        }

        active.sort(Comparator
                .comparing((Appointment appointment) -> !isInConsultation(appointment))
                .thenComparing(Comparator.comparingInt(
                        (Appointment appointment) -> priorityValue(appointment.getPriority())).reversed())
                .thenComparing(appointment -> appointment.getCheckInTime(), Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(appointment -> appointment.getAppointmentTime(), Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(appointment -> appointment.getId(), Comparator.nullsLast(Comparator.naturalOrder())));

        int expectedDuration = expectedConsultationDuration(doctorId);
        LocalDateTime now = LocalDateTime.now();
        for (int index = 0; index < active.size(); index++) {
            Appointment appointment = active.get(index);
            appointment.setQueuePosition(index + 1);
            appointment.setEstimatedWaitTime(waitBefore(index, active, expectedDuration, now));
        }

        appointmentRepository.saveAll(dayAppointments);
    }

    private boolean isActiveQueueAppointment(Appointment appointment) {
        if (appointment.getCheckInTime() == null) {
            return false;
        }
        return "Checked In".equalsIgnoreCase(appointment.getStatus())
                || "In Consultation".equalsIgnoreCase(appointment.getStatus());
    }

    private boolean isInConsultation(Appointment appointment) {
        return "In Consultation".equalsIgnoreCase(appointment.getStatus());
    }

    private int waitBefore(int index, List<Appointment> queue, int expectedDuration, LocalDateTime now) {
        int wait = 0;
        for (int aheadIndex = 0; aheadIndex < index; aheadIndex++) {
            Appointment ahead = queue.get(aheadIndex);
            if (isInConsultation(ahead) && ahead.getConsultationStartTime() != null) {
                long elapsed = Math.max(0, Duration.between(ahead.getConsultationStartTime(), now).toMinutes());
                wait += Math.max(0, expectedDuration - (int) elapsed);
            } else {
                wait += expectedDuration;
            }
        }
        return wait;
    }

    private int expectedConsultationDuration(Long doctorId) {
        List<Appointment> completed = appointmentRepository
                .findTop20ByDoctorIdAndStatusIgnoreCaseOrderByAppointmentDateDescAppointmentTimeDesc(doctorId,
                        "Completed");
        List<Integer> samples = completed.stream()
                .map(appointment -> appointment.getActualConsultationDuration())
                .filter(minutes -> minutes != null && minutes > 0)
                .toList();
        if (samples.size() >= MIN_HISTORY_SAMPLES) {
            return (int) Math.round(samples.stream()
                    .mapToInt(minutes -> minutes == null ? 0 : minutes)
                    .average()
                    .orElse(DEFAULT_CONSULTATION_MINUTES));
        }
        return doctorRepository.findById(doctorId)
                .map(doctor -> doctor.getConsultationDuration())
                .filter(minutes -> minutes > 0)
                .orElse(DEFAULT_CONSULTATION_MINUTES);
    }

    private int priorityValue(String priority) {
        if ("Emergency".equalsIgnoreCase(priority)) {
            return 3;
        }
        if ("Urgent".equalsIgnoreCase(priority)) {
            return 2;
        }
        return 1;
    }
}
