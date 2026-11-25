package MEDISIUM;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@Entity
public class Appointment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    private Long patientId;

    @NotNull
    private Long doctorId;

    @NotBlank
    private String appointmentDate;

    @NotBlank
    private String appointmentTime;

    @NotBlank
    private String reason;

    private String status;

    // Consultation tracking fields
    private java.time.LocalDateTime checkInTime;
    private java.time.LocalDateTime consultationStartTime;
    private java.time.LocalDateTime consultationEndTime;
    private Integer actualConsultationDuration;

    private String priority;

    private Integer queuePosition;

    private Integer estimatedWaitTime;

    public Appointment() {

    }

    public Appointment(
            Long patientId,
            Long doctorId,
            String appointmentDate,
            String appointmentTime,
            String reason,
            String status,
            String priority) {

        this.patientId = patientId;
        this.doctorId = doctorId;
        this.appointmentDate = appointmentDate;
        this.appointmentTime = appointmentTime;
        this.reason = reason;
        this.status = status;
        this.priority = priority;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getPatientId() {
        return patientId;
    }

    public void setPatientId(Long patientId) {
        this.patientId = patientId;
    }

    public Long getDoctorId() {
        return doctorId;
    }

    public void setDoctorId(Long doctorId) {
        this.doctorId = doctorId;
    }

    public String getAppointmentDate() {
        return appointmentDate;
    }

    public void setAppointmentDate(String appointmentDate) {
        this.appointmentDate = appointmentDate;
    }

    public String getAppointmentTime() {
        return appointmentTime;
    }

    public void setAppointmentTime(String appointmentTime) {
        this.appointmentTime = appointmentTime;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getPriority() {
        return priority;
    }

    public void setPriority(String priority) {
        this.priority = priority;
    }

    public Integer getQueuePosition() {
        return queuePosition;
    }

    public void setQueuePosition(Integer queuePosition) {
        this.queuePosition = queuePosition;
    }

    public Integer getEstimatedWaitTime() {
        return estimatedWaitTime;
    }

    public void setEstimatedWaitTime(Integer estimatedWaitTime) {
        this.estimatedWaitTime = estimatedWaitTime;
    }

    // Consultation tracking getters and setters
    public java.time.LocalDateTime getCheckInTime() {
        return checkInTime;
    }

    public void setCheckInTime(java.time.LocalDateTime checkInTime) {
        this.checkInTime = checkInTime;
    }

    public java.time.LocalDateTime getConsultationStartTime() {
        return consultationStartTime;
    }

    public void setConsultationStartTime(java.time.LocalDateTime consultationStartTime) {
        this.consultationStartTime = consultationStartTime;
    }

    public java.time.LocalDateTime getConsultationEndTime() {
        return consultationEndTime;
    }

    public void setConsultationEndTime(java.time.LocalDateTime consultationEndTime) {
        this.consultationEndTime = consultationEndTime;
    }

    public Integer getActualConsultationDuration() {
        return actualConsultationDuration;
    }

    public void setActualConsultationDuration(Integer actualConsultationDuration) {
        this.actualConsultationDuration = actualConsultationDuration;
    }
}
