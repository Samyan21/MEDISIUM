package MEDISIUM;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.HttpStatusCodeException;

/**
 * Service for sending appointment created events to n8n workflow system.
 * This service is designed to be called after a database transaction commits
 * to ensure that appointments are only confirmed when they are actually saved.
 */
@Service
public class N8nWebhookService {

    private static final Logger LOGGER = LoggerFactory.getLogger(N8nWebhookService.class);
    private final RestTemplate restTemplate;

    // Configuration properties
    @Value("${medisium.n8n.enabled:false}")
    private boolean enabled;

    @Value("${medisium.n8n.url:}")
    private String webhookUrl;

    @Value("${medisium.n8n.secret:}")
    private String webhookSecret;

    @Value("${medisium.n8n.timeout:10}")
    private int timeoutSeconds;

    @Value("${medisium.n8n.max-retries:3}")
    private int maxRetries;

    @Value("${medisium.otp.from:}")
    private String senderEmail;

    // Idempotency tracking: appointmentId -> lastSentTimestamp
    // Using ConcurrentHashMap for thread-safe access without synchronization
    private final Map<Long, Long> lastSentTimes = new ConcurrentHashMap<>();

    // Minimum time between webhook calls for the same appointment (1 minute)
    private static final long MIN_INTERVAL_MS = TimeUnit.MINUTES.toMillis(1);

    public N8nWebhookService(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    /** Queue an appointment notification to run only after the owning database transaction commits. */
    public void sendAppointmentCreatedEventAfterCommit(Long appointmentId, Long patientId, Long doctorId,
            String appointmentDate, String appointmentTime, String reason, String patientName,
            String patientEmail, String doctorName, String doctorSpecialization) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            LOGGER.warn("Skipping appointment webhook because no transaction synchronization is active");
            return;
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    sendAppointmentCreatedEvent(appointmentId, patientId, doctorId, appointmentDate,
                            appointmentTime, reason, patientName, patientEmail, doctorName,
                            doctorSpecialization);
                } catch (Exception exception) {
                    LOGGER.error("Failed to send appointment created event to n8n webhook: {}",
                            exception.getMessage(), exception);
                }
            }
        });
    }

    @PostConstruct
    void configureTimeouts() {
        // Configure timeout
        if (this.restTemplate.getRequestFactory() instanceof org.springframework.http.client.SimpleClientHttpRequestFactory factory) {
            int timeoutMillis = Math.max(1, Math.min(timeoutSeconds, 300)) * 1000;
            factory.setConnectTimeout(timeoutMillis);
            factory.setReadTimeout(timeoutMillis);
        }
    }

    /**
     * Sends an appointment created event to the n8n webhook.
     *
     * @param appointmentId The ID of the created appointment
     * @param patientId The ID of the patient
     * @param doctorId The ID of the doctor
     * @param appointmentDate The date of the appointment
     * @param appointmentTime The time of the appointment
     * @param reason The reason for the appointment
     * @return true if the event was sent successfully, false otherwise
     */
    public boolean sendAppointmentCreatedEvent(Long appointmentId, Long patientId, Long doctorId,
                                               String appointmentDate, String appointmentTime, String reason) {
        return sendAppointmentCreatedEvent(appointmentId, patientId, doctorId, appointmentDate,
                appointmentTime, reason, null, null, null, null);
    }

    public boolean sendAppointmentCreatedEvent(Long appointmentId, Long patientId, Long doctorId,
            String appointmentDate, String appointmentTime, String reason, String patientName,
            String patientEmail, String doctorName, String doctorSpecialization) {
        // Check if integration is enabled
        if (!enabled) {
            LOGGER.debug("n8n integration is disabled, skipping webhook notification");
            return true; // Not an error, just disabled
        }

        if (patientEmail == null || patientEmail.isBlank()) {
            LOGGER.info("Skipping appointment email webhook because the patient has no email address");
            return false;
        }

        // Check idempotency: avoid sending duplicate webhooks too quickly
        long now = System.currentTimeMillis();
        Long lastSent = lastSentTimes.get(appointmentId);
        if (lastSent != null && (now - lastSent) < MIN_INTERVAL_MS) {
            LOGGER.debug("Skipping webhook for appointment {} - too soon since last call ({} ms ago)",
                    appointmentId, now - lastSent);
            return true; // Not an error, just skipped due to idempotency
        }

        // Validate configuration
        if (webhookUrl == null || webhookUrl.isBlank()) {
            LOGGER.warn("n8n webhook URL is not configured, skipping notification");
            return false;
        }

        if (webhookSecret == null || webhookSecret.isBlank()) {
            LOGGER.warn("n8n webhook secret is not configured, skipping notification for security reasons");
            return false;
        }

        // Prepare the payload
        Map<String, Object> payload = new HashMap<>();
        payload.put("appointmentId", appointmentId);
        payload.put("patientId", patientId);
        payload.put("doctorId", doctorId);
        payload.put("appointmentDate", appointmentDate);
        payload.put("appointmentTime", appointmentTime);
        payload.put("reason", reason);
        payload.put("patientName", patientName);
        payload.put("patientEmail", patientEmail);
        payload.put("doctorName", doctorName);
        payload.put("doctorSpecialization", doctorSpecialization);
        payload.put("fromEmail", senderEmail);
        payload.put("timestamp", java.time.Instant.now().toString());

        // Prepare headers
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Medisium-Signature", webhookSecret); // Simple secret authentication

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(payload, headers);

        // Try to send the webhook with retries
        int attempt = 0;
        boolean success = false;
        while (attempt <= maxRetries && !success) {
            try {
                LOGGER.info("Sending appointment created event to n8n webhook (attempt {}/{}): {}",
                        attempt + 1, maxRetries + 1, appointmentId);

                ResponseEntity<String> response = restTemplate.postForEntity(webhookUrl, entity, String.class);

                if (response.getStatusCode().is2xxSuccessful()) {
                    LOGGER.info("Successfully sent appointment created event to n8n webhook: {}",
                            appointmentId);
                    success = true;
                    // Update last sent time only on success
                    lastSentTimes.put(appointmentId, System.currentTimeMillis());
                } else {
                    LOGGER.warn("Received non-success status code from n8n webhook");
                }
            } catch (ResourceAccessException e) {
                LOGGER.warn("Failed to connect to n8n webhook (attempt {}/{}): {}",
                        attempt + 1, maxRetries + 1, e.getMessage());
            } catch (HttpStatusCodeException e) {
                LOGGER.warn("n8n webhook returned HTTP {} (attempt {}/{})",
                        e.getStatusCode().value(), attempt + 1, maxRetries + 1);
                if (e.getStatusCode().value() < 500) {
                    break;
                }
            } catch (Exception e) {
                LOGGER.error("Unexpected error sending event to n8n webhook: {}", e.getMessage(), e);
                // For unexpected errors, don't retry as they're likely not transient
                break;
            }

            if (!success && attempt < maxRetries) {
                // Wait before retrying (exponential backoff)
                try {
                    Thread.sleep((long) Math.pow(2, attempt) * 1000);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
            attempt++;
        }

        if (!success) {
            LOGGER.error("Failed to send appointment created event to n8n webhook after {} attempts",
                    maxRetries + 1);
        }

        return success;
    }
}
