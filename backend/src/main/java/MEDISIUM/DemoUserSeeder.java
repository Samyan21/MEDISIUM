package MEDISIUM;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Component
@ConditionalOnProperty(name = "medisium.bootstrap.enabled", havingValue = "true", matchIfMissing = true)
public class DemoUserSeeder implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DemoUserSeeder.class);
    private final ApplicationUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final String adminUsername;
    private final String adminPassword;
    private final String adminEmail;
    private final String patientUsername;
    private final String patientPassword;
    private final String patientEmail;
    private final String doctorUsername;
    private final String doctorPassword;
    private final String doctorEmail;
    private final String receptionistUsername;
    private final String receptionistPassword;
    private final String receptionistEmail;

    public DemoUserSeeder(ApplicationUserRepository users, PasswordEncoder passwordEncoder,
            @Value("${medisium.demo.hospital.username:admin}") String adminUsername,
            @Value("${medisium.demo.hospital.password:}") String adminPassword,
            @Value("${medisium.demo.admin.email:}") String adminEmail,
            @Value("${medisium.demo.patient.username:patient}") String patientUsername,
            @Value("${medisium.demo.patient.password:}") String patientPassword,
            @Value("${medisium.demo.patient.email:}") String patientEmail,
            @Value("${medisium.demo.doctor.username:}") String doctorUsername,
            @Value("${medisium.demo.doctor.password:}") String doctorPassword,
            @Value("${medisium.demo.doctor.email:}") String doctorEmail,
            @Value("${medisium.demo.receptionist.username:}") String receptionistUsername,
            @Value("${medisium.demo.receptionist.password:}") String receptionistPassword,
            @Value("${medisium.demo.receptionist.email:}") String receptionistEmail) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.adminUsername = adminUsername;
        this.adminPassword = adminPassword;
        this.adminEmail = adminEmail;
        this.patientUsername = patientUsername;
        this.patientPassword = patientPassword;
        this.patientEmail = patientEmail;
        this.doctorUsername = doctorUsername;
        this.doctorPassword = doctorPassword;
        this.doctorEmail = doctorEmail;
        this.receptionistUsername = receptionistUsername;
        this.receptionistPassword = receptionistPassword;
        this.receptionistEmail = receptionistEmail;
        log.info("DemoUserSeeder constructed - bootstrap.enabled=true, adminUsername={}, adminPassword={}, adminEmail={}",
                adminUsername, adminPassword != null && !adminPassword.isBlank() ? "[SET]" : "[EMPTY]", adminEmail);
        log.info("DemoUserSeeder constructed - patientUsername={}, patientPassword={}, patientEmail={}",
                patientUsername, patientPassword != null && !patientPassword.isBlank() ? "[SET]" : "[EMPTY]", patientEmail);
    }

    @PostConstruct
    public void init() {
        log.info("DemoUserSeeder @PostConstruct - bean initialized");
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        log.info("DemoUserSeeder.run() called - starting user seeding");
        seed(adminUsername, adminEmail, adminPassword, UserRole.ADMIN);
        seedOptional(patientUsername, patientEmail, patientPassword, UserRole.PATIENT);
        seedOptional(doctorUsername, doctorEmail, doctorPassword, UserRole.DOCTOR);
        seedOptional(receptionistUsername, receptionistEmail, receptionistPassword, UserRole.RECEPTIONIST);
        log.info("DemoUserSeeder.run() completed");
    }

    private void seedOptional(String username, String email, String password, UserRole role) {
        if (username != null && !username.isBlank() && password != null && !password.isBlank()) {
            seed(username, email, password, role);
        }
    }

    private void seed(String username, String email, String password, UserRole role) {
        log.info("DemoUserSeeder.seed() called for username={}, role={}", username, role);
        if (username == null || username.isBlank()) {
            throw new IllegalStateException("The initial administrator username must be configured");
        }
        if (users.findByUsernameIgnoreCase(username.trim()).isPresent()) {
            log.info("DemoUserSeeder.seed() - user {} already exists, skipping", username);
            return;
        }
        if (password == null || password.isBlank()) {
            log.error("DemoUserSeeder.seed() - password is blank for user {}", username);
            throw new IllegalStateException("Demo account credentials must be provided through environment variables");
        }
        if (password.length() < 12 || password.length() > 128
                || !password.matches(".*[A-Z].*")
                || !password.matches(".*[a-z].*")
                || !password.matches(".*[0-9].*")) {
            log.error("DemoUserSeeder.seed() - password validation failed for user {}", username);
            throw new IllegalStateException(
                    "Initial account passwords must be 12-128 characters and include uppercase, lowercase, and numeric characters");
        }
        users.save(new ApplicationUser(username.trim(), blankToNull(email),
                passwordEncoder.encode(password), role));
        log.info("DemoUserSeeder.seed() - created user {} with role {}", username, role);
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
