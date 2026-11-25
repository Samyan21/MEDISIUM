package MEDISIUM;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "hospital_registrations", uniqueConstraints = {
        @UniqueConstraint(name = "uk_hospital_registrations_user", columnNames = "user_id"),
        @UniqueConstraint(name = "uk_hospital_registrations_license", columnNames = "registration_number")
})
public class HospitalRegistration {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private ApplicationUser user;

    @Column(name = "hospital_name", nullable = false, length = 160)
    private String hospitalName;

    @Column(name = "contact_name", nullable = false, length = 120)
    private String contactName;

    @Column(name = "contact_phone", nullable = false, length = 32)
    private String contactPhone;

    @Column(name = "facility_type", nullable = false, length = 40)
    private String facilityType;

    @Column(name = "registration_number", nullable = false, length = 80)
    private String registrationNumber;

    @Column(name = "address_line", nullable = false, length = 200)
    private String addressLine;

    @Column(nullable = false, length = 100)
    private String city;

    @Column(nullable = false, length = 100)
    private String state;

    @Column(name = "postal_code", nullable = false, length = 20)
    private String postalCode;

    @Column(length = 200)
    private String website;

    @Column(nullable = false, length = 24)
    private String status = "PENDING";

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected HospitalRegistration() { }

    public HospitalRegistration(ApplicationUser user, Details details) {
        this.user = user;
        this.hospitalName = details.hospitalName().trim();
        this.contactName = details.contactName().trim();
        this.contactPhone = details.contactPhone().trim();
        this.facilityType = details.facilityType().trim();
        this.registrationNumber = details.registrationNumber().trim();
        this.addressLine = details.addressLine().trim();
        this.city = details.city().trim();
        this.state = details.state().trim();
        this.postalCode = details.postalCode().trim();
        this.website = details.website() == null || details.website().isBlank() ? null : details.website().trim();
    }

    public Long getId() { return id; }
    public ApplicationUser getUser() { return user; }
    public String getHospitalName() { return hospitalName; }
    public String getContactName() { return contactName; }
    public String getContactPhone() { return contactPhone; }
    public String getFacilityType() { return facilityType; }
    public String getRegistrationNumber() { return registrationNumber; }
    public String getAddressLine() { return addressLine; }
    public String getCity() { return city; }
    public String getState() { return state; }
    public String getPostalCode() { return postalCode; }
    public String getWebsite() { return website; }
    public String getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }

    public record Details(String hospitalName, String contactName, String contactPhone, String facilityType,
            String registrationNumber, String addressLine, String city, String state, String postalCode,
            String website) implements java.io.Serializable { }
}
