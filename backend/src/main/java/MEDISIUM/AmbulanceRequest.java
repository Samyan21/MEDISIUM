package MEDISIUM;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "ambulance_requests")
public class AmbulanceRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 36)
    private String trackingToken;

    @Column(length = 100)
    private String contactName;

    @Column(length = 32)
    private String contactPhone;

    @Column(length = 40)
    private String emergencyType;

    @Column(length = 500)
    private String notes;

    @Column(nullable = false)
    private double latitude;

    @Column(nullable = false)
    private double longitude;

    private Double accuracyMeters;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(length = 40)
    private String ambulanceCode;

    @Column(length = 100)
    private String driverName;

    @Column(length = 32)
    private String driverPhone;

    private Integer etaMinutes;
    private Double ambulanceLatitude;
    private Double ambulanceLongitude;
    private Instant locationUpdatedAt;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    private Instant updatedAt;

    @PrePersist
    void initializeTimestamps() {
        Instant now = Instant.now();
        if (trackingToken == null || trackingToken.isBlank()) {
            trackingToken = UUID.randomUUID().toString();
        }
        if (status == null || status.isBlank()) {
            status = "REQUESTED";
        }
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
    }

    public void touch() {
        updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTrackingToken() { return trackingToken; }
    public void setTrackingToken(String trackingToken) { this.trackingToken = trackingToken; }
    public String getContactName() { return contactName; }
    public void setContactName(String contactName) { this.contactName = contactName; }
    public String getContactPhone() { return contactPhone; }
    public void setContactPhone(String contactPhone) { this.contactPhone = contactPhone; }
    public String getEmergencyType() { return emergencyType; }
    public void setEmergencyType(String emergencyType) { this.emergencyType = emergencyType; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public double getLatitude() { return latitude; }
    public void setLatitude(double latitude) { this.latitude = latitude; }
    public double getLongitude() { return longitude; }
    public void setLongitude(double longitude) { this.longitude = longitude; }
    public Double getAccuracyMeters() { return accuracyMeters; }
    public void setAccuracyMeters(Double accuracyMeters) { this.accuracyMeters = accuracyMeters; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; touch(); }
    public String getAmbulanceCode() { return ambulanceCode; }
    public void setAmbulanceCode(String ambulanceCode) { this.ambulanceCode = ambulanceCode; touch(); }
    public String getDriverName() { return driverName; }
    public void setDriverName(String driverName) { this.driverName = driverName; touch(); }
    public String getDriverPhone() { return driverPhone; }
    public void setDriverPhone(String driverPhone) { this.driverPhone = driverPhone; touch(); }
    public Integer getEtaMinutes() { return etaMinutes; }
    public void setEtaMinutes(Integer etaMinutes) { this.etaMinutes = etaMinutes; touch(); }
    public Double getAmbulanceLatitude() { return ambulanceLatitude; }
    public void setAmbulanceLatitude(Double ambulanceLatitude) { this.ambulanceLatitude = ambulanceLatitude; touch(); }
    public Double getAmbulanceLongitude() { return ambulanceLongitude; }
    public void setAmbulanceLongitude(Double ambulanceLongitude) { this.ambulanceLongitude = ambulanceLongitude; touch(); }
    public Instant getLocationUpdatedAt() { return locationUpdatedAt; }
    public void setLocationUpdatedAt(Instant locationUpdatedAt) { this.locationUpdatedAt = locationUpdatedAt; touch(); }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
