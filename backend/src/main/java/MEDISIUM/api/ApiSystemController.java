package MEDISIUM.api;

import java.util.Map;
import javax.sql.DataSource;
import java.sql.SQLException;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class ApiSystemController {
    private final DataSource dataSource;

    public ApiSystemController(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, String>> health() {
        try (var connection = dataSource.getConnection()) {
            if (connection.isValid(2)) {
                return ResponseEntity.ok(Map.of("status", "UP"));
            }
        } catch (SQLException ignored) {
            // Keep infrastructure details out of the public readiness response.
        }
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("status", "DOWN"));
    }

    @GetMapping
    public Map<String, Object> apiCatalog() {
        return Map.ofEntries(
                Map.entry("health", "/api/health"),
                Map.entry("csrf", "/api/csrf"),
                Map.entry("dashboard", "/api/dashboard/summary"),
                Map.entry("patients", "/api/patients"),
                Map.entry("doctors", "/api/doctors"),
                Map.entry("departments", "/api/departments"),
                Map.entry("appointments", "/api/appointments"),
                Map.entry("appointmentSlots", "/api/appointments/available-slots?doctorId={id}&date=yyyy-MM-dd"),
                Map.entry("ambulanceRequests", "/api/ambulances/requests"),
                Map.entry("ambulanceTracking", "/api/ambulances/tracking/{trackingToken}"),
                Map.entry("medicalRecords", "/api/medical-records"),
                Map.entry("prescriptions", "/api/prescriptions"),
                Map.entry("billing", "/api/billing"));
    }

    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken token) {
        return Map.of("headerName", token.getHeaderName(), "parameterName", token.getParameterName(),
                "token", token.getToken());
    }
}
