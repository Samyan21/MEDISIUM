package MEDISIUM.api;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import MEDISIUM.AmbulanceRequest;
import MEDISIUM.AmbulanceRequestRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@RestController
@RequestMapping("/api/ambulances")
public class AmbulanceApiController {

    private static final Set<String> STATUSES = Set.of(
            "REQUESTED", "DISPATCHED", "EN_ROUTE", "ARRIVED", "COMPLETED", "CANCELLED");

    private final AmbulanceRequestRepository requests;

    public AmbulanceApiController(AmbulanceRequestRepository requests) {
        this.requests = requests;
    }

    /** Public, one-tap emergency intake. Location is supplied by the browser GPS API. */
    @PostMapping("/requests")
    public ResponseEntity<RequestCreated> create(@Valid @RequestBody NewRequest body) {
        AmbulanceRequest request = new AmbulanceRequest();
        request.setContactName(trimToNull(body.contactName()));
        request.setContactPhone(trimToNull(body.contactPhone()));
        request.setEmergencyType(trimToNull(body.emergencyType()));
        request.setNotes(trimToNull(body.notes()));
        request.setLatitude(body.latitude());
        request.setLongitude(body.longitude());
        request.setAccuracyMeters(body.accuracyMeters());
        request.setStatus("REQUESTED");
        AmbulanceRequest saved = requests.save(request);
        return ResponseEntity.created(URI.create("/api/ambulances/requests/" + saved.getId()))
                .body(new RequestCreated(saved.getTrackingToken(), saved.getStatus(), saved.getCreatedAt(),
                        "/ambulance/track/" + saved.getTrackingToken()));
    }

    /** Dispatcher board data; caller details and precise coordinates require sign-in. */
    @GetMapping("/requests")
    public List<DispatcherRequest> list() {
        return requests.findAllByOrderByCreatedAtDesc().stream().map(DispatcherRequest::from).toList();
    }

    @GetMapping("/requests/{id}")
    public DispatcherRequest get(@PathVariable Long id) {
        return DispatcherRequest.from(findRequest(id));
    }

    /** Limited fields for a person following their own request using an unguessable token. */
    @GetMapping("/tracking/{token}")
    public PublicTracking tracking(@PathVariable String token) {
        AmbulanceRequest request = requests.findByTrackingToken(token)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Tracking link not found"));
        return PublicTracking.from(request);
    }

    @PatchMapping("/requests/{id}/dispatch")
    public DispatcherRequest dispatch(@PathVariable Long id, @Valid @RequestBody DispatchUpdate body) {
        AmbulanceRequest request = findRequest(id);
        if (!Set.of("REQUESTED", "DISPATCHED").contains(request.getStatus())) {
            throw new ResponseStatusException(BAD_REQUEST, "Only a new or assigned request can be dispatched");
        }
        request.setAmbulanceCode(body.ambulanceCode().trim());
        request.setDriverName(trimToNull(body.driverName()));
        request.setDriverPhone(trimToNull(body.driverPhone()));
        request.setEtaMinutes(body.etaMinutes());
        request.setStatus("DISPATCHED");
        return DispatcherRequest.from(requests.save(request));
    }

    @PatchMapping("/requests/{id}/status")
    public DispatcherRequest updateStatus(@PathVariable Long id, @Valid @RequestBody StatusUpdate body) {
        AmbulanceRequest request = findRequest(id);
        String next = body.status().trim().toUpperCase(Locale.ROOT);
        if (!STATUSES.contains(next)) {
            throw new ResponseStatusException(BAD_REQUEST, "Unsupported ambulance status");
        }
        if (!canTransition(request.getStatus(), next)) {
            throw new ResponseStatusException(BAD_REQUEST,
                    "Cannot move an ambulance request from " + request.getStatus() + " to " + next);
        }
        request.setStatus(next);
        return DispatcherRequest.from(requests.save(request));
    }

    /** Called by the signed-in ambulance driver's phone while live GPS sharing is enabled. */
    @PutMapping("/requests/{id}/location")
    public DispatcherRequest updateLocation(@PathVariable Long id, @Valid @RequestBody LocationUpdate body) {
        AmbulanceRequest request = findRequest(id);
        if (!Set.of("DISPATCHED", "EN_ROUTE").contains(request.getStatus())) {
            throw new ResponseStatusException(BAD_REQUEST, "Assign this ambulance before sharing its location");
        }
        if (Set.of("ARRIVED", "COMPLETED", "CANCELLED").contains(request.getStatus())) {
            throw new ResponseStatusException(BAD_REQUEST, "Location sharing is closed for this request");
        }
        request.setAmbulanceLatitude(body.latitude());
        request.setAmbulanceLongitude(body.longitude());
        request.setLocationUpdatedAt(Instant.now());
        if ("DISPATCHED".equals(request.getStatus())) {
            request.setStatus("EN_ROUTE");
        }
        return DispatcherRequest.from(requests.save(request));
    }

    private AmbulanceRequest findRequest(Long id) {
        return requests.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Ambulance request not found"));
    }

    private boolean canTransition(String current, String next) {
        if (current.equals(next)) return true;
        return switch (current) {
            case "REQUESTED" -> Set.of("DISPATCHED", "CANCELLED").contains(next);
            case "DISPATCHED" -> Set.of("EN_ROUTE", "ARRIVED", "CANCELLED").contains(next);
            case "EN_ROUTE" -> Set.of("ARRIVED", "CANCELLED").contains(next);
            case "ARRIVED" -> Set.of("COMPLETED", "CANCELLED").contains(next);
            default -> false;
        };
    }

    private String trimToNull(String value) {
        if (value == null || value.isBlank()) return null;
        return value.trim();
    }

    public record NewRequest(
            @NotNull @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
            @NotNull @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude,
            @DecimalMin("0.0") @DecimalMax("200000.0") Double accuracyMeters,
            @Size(max = 100) String contactName,
            @Size(max = 32) String contactPhone,
            @Size(max = 40) String emergencyType,
            @Size(max = 500) String notes) {
    }

    public record DispatchUpdate(
            @jakarta.validation.constraints.NotBlank @Size(max = 40) String ambulanceCode,
            @Size(max = 100) String driverName,
            @Size(max = 32) String driverPhone,
            @Min(0) @Max(360) Integer etaMinutes) {
    }

    public record StatusUpdate(@jakarta.validation.constraints.NotBlank @Size(max = 24) String status) {
    }

    public record LocationUpdate(
            @NotNull @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
            @NotNull @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude) {
    }

    public record RequestCreated(String trackingToken, String status, Instant createdAt, String trackingUrl) {
    }

    public record DispatcherRequest(
            Long id, String trackingToken, String contactName, String contactPhone, String emergencyType,
            String notes, double latitude, double longitude, Double accuracyMeters, String status,
            String ambulanceCode, String driverName, String driverPhone, Integer etaMinutes,
            Double ambulanceLatitude, Double ambulanceLongitude, Instant locationUpdatedAt,
            Instant createdAt, Instant updatedAt) {
        static DispatcherRequest from(AmbulanceRequest request) {
            return new DispatcherRequest(request.getId(), request.getTrackingToken(), request.getContactName(),
                    request.getContactPhone(), request.getEmergencyType(), request.getNotes(), request.getLatitude(),
                    request.getLongitude(), request.getAccuracyMeters(), request.getStatus(), request.getAmbulanceCode(),
                    request.getDriverName(), request.getDriverPhone(), request.getEtaMinutes(),
                    request.getAmbulanceLatitude(), request.getAmbulanceLongitude(), request.getLocationUpdatedAt(),
                    request.getCreatedAt(), request.getUpdatedAt());
        }
    }

    public record PublicTracking(
            String status, double latitude, double longitude, String ambulanceCode, Integer etaMinutes,
            Double ambulanceLatitude, Double ambulanceLongitude, Instant locationUpdatedAt, Instant updatedAt) {
        static PublicTracking from(AmbulanceRequest request) {
            return new PublicTracking(request.getStatus(), request.getLatitude(), request.getLongitude(),
                    request.getAmbulanceCode(), request.getEtaMinutes(), request.getAmbulanceLatitude(),
                    request.getAmbulanceLongitude(), request.getLocationUpdatedAt(), request.getUpdatedAt());
        }
    }
}
