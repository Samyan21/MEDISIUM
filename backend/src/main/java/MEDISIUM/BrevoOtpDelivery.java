package MEDISIUM;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Year;
import java.util.HashMap;
import java.util.Map;

/**
 * Sends OTP emails via Brevo (Sendinblue) REST API over HTTPS (port 443).
 * Used as fallback when SMTP ports are blocked (e.g., Render Free Tier).
 * Activated when BREVO_API_KEY environment variable is set (checked via Spring property and System.getenv).
 */
@Component
public class BrevoOtpDelivery {

    private static final Logger logger = LoggerFactory.getLogger(BrevoOtpDelivery.class);

    private final String apiKey;
    private final String apiUrl;
    private final String senderEmail;
    private final String senderName;
    private RestClient restClient;
    private boolean enabled;

    public BrevoOtpDelivery(
            @Value("${brevo.api.key:}") String apiKey,
            @Value("${brevo.api.url:https://api.brevo.com/v3/smtp/email}") String apiUrl,
            @Value("${brevo.sender.email:noreply@localhost}") String senderEmail,
            @Value("${brevo.sender.name:MediSium}") String senderName) {
        // Check both Spring property and system environment variable for BREVO_API_KEY
        String envApiKey = System.getenv("BREVO_API_KEY");
        String rawKey = (apiKey != null && !apiKey.isBlank()) ? apiKey : envApiKey;
        // Sanitize: trim whitespace and strip surrounding single/double quotes
        this.apiKey = sanitizeApiKey(rawKey);
        this.apiUrl = apiUrl;
        this.senderEmail = senderEmail;
        this.senderName = senderName;
    }

    /**
     * Sanitize API key by trimming whitespace and removing surrounding quotes.
     */
    private static String sanitizeApiKey(String key) {
        if (key == null) return null;
        String trimmed = key.trim();
        // Strip surrounding single or double quotes
        if ((trimmed.startsWith("\"") && trimmed.endsWith("\""))
                || (trimmed.startsWith("'") && trimmed.endsWith("'"))) {
            trimmed = trimmed.substring(1, trimmed.length() - 1);
        }
        return trimmed;
    }

    @PostConstruct
    void init() {
        enabled = apiKey != null && !apiKey.isBlank() && !apiKey.contains("replace-with");
        if (enabled) {
            restClient = RestClient.builder()
                    .baseUrl(apiUrl)
                    // Brevo uses "api-key" header (NOT Authorization: Bearer)
                    .defaultHeader("api-key", apiKey)
                    .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                    .build();
            logApiKeyInfo("Brevo OTP delivery enabled (REST API over port 443)");
        } else {
            logger.info("Brevo OTP delivery disabled (no BREVO_API_KEY configured)");
        }
    }

    private void logApiKeyInfo(String message) {
        if (apiKey != null && !apiKey.isBlank()) {
            int len = apiKey.length();
            String prefix = len >= 4 ? apiKey.substring(0, 4) : "***";
            String suffix = len >= 4 ? apiKey.substring(len - 4) : "***";
            logger.info("{} | keyLen={} prefix={} suffix={}", message, len, prefix, suffix);
        } else {
            logger.info(message);
        }
    }

    /**
     * Send OTP via Brevo REST API.
     * @param recipientEmail the email address to send the OTP to
     * @param code the 6-digit verification code
     * @return true if sent successfully, false otherwise
     */
    public boolean sendOtp(String recipientEmail, String code) {
        if (!enabled) {
            logger.warn("Brevo OTP delivery not enabled, skipping");
            return false;
        }

        try {
            Map<String, Object> payload = new HashMap<>();
            payload.put("sender", Map.of("email", senderEmail, "name", senderName));
            payload.put("to", new Object[]{Map.of("email", recipientEmail)});
            payload.put("subject", "MediSium verification code");
            payload.put("textContent", buildPlainText(code));
            payload.put("htmlContent", buildHtmlText(code));

            // Log masked key info on each send for debugging
            int len = apiKey.length();
            String prefix = len >= 4 ? apiKey.substring(0, 4) : "***";
            String suffix = len >= 4 ? apiKey.substring(len - 4) : "***";
            logger.debug("Sending OTP via Brevo | keyLen={} prefix={} suffix={}", len, prefix, suffix);

            restClient.post()
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();

            logger.info("OTP sent via Brevo API to {}", maskEmail(recipientEmail));
            return true;

        } catch (RestClientResponseException e) {
            HttpStatusCode statusCode = e.getStatusCode();
            String responseBody = e.getResponseBodyAsString();
            logger.error("Brevo API returned non-2xx status {} for {}: Response body: {}",
                    statusCode, maskEmail(recipientEmail), responseBody);
            return false;
        } catch (Exception e) {
            logger.error("Failed to send OTP via Brevo API to {}: {}", maskEmail(recipientEmail), e.getMessage());
            return false;
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    /**
     * Get the API key for logging purposes (will be masked by caller).
     * Only returns the key if enabled, otherwise returns null.
     */
    public String getApiKeyForLogging() {
        return enabled ? apiKey : null;
    }

    /**
     * Get the sender email for logging purposes.
     */
    public String getSenderEmail() {
        return senderEmail;
    }

    private String buildPlainText(String code) {
        return """
                MediSium verification code

                You requested a one-time code for sign-in, registration, or password recovery.

                Your code: %s

                This code expires in 5 minutes. Do not share it with anyone. If you did not request it, ignore this email.

                © %d MediSium. All rights reserved.
                """.formatted(code, Year.now().getValue());
    }

    private String buildHtmlText(String code) {
        return """
                <!doctype html>
                <html><head><meta charset="UTF-8"><style>
                  body { font-family: Arial, sans-serif; line-height: 1.6; color: #263746; }
                  .container { max-width: 600px; margin: 0 auto; padding: 24px; }
                  .header { background: #102b40; color: #fff; padding: 20px; text-align: center; }
                  .content { background: #f7f9f8; padding: 24px; }
                  .code { background: #e3f2fd; border: 2px solid #102b40; border-radius: 8px;
                          padding: 18px; text-align: center; font-size: 32px; font-weight: bold;
                          letter-spacing: 8px; margin: 20px 0; }
                  .footer { text-align: center; padding: 20px; font-size: 13px; color: #687784; }
                </style></head><body><div class="container">
                  <div class="header"><h1>MediSium</h1><p>Connected care</p></div>
                  <div class="content"><p>Hello,</p>
                    <p>You requested a one-time code for sign-in, registration, or password recovery.</p>
                    <div class="code">%s</div>
                    <p>This code expires in <strong>5 minutes</strong>. Do not share it with anyone.</p>
                    <p>If you did not request it, you can ignore this email.</p>
                  </div>
                  <div class="footer">© %d MediSium. All rights reserved.</div>
                </div></body></html>
                """.formatted(escapeHtml(code), Year.now().getValue());
    }

    private String escapeHtml(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    private String maskEmail(String email) {
        if (email == null || !email.contains("@")) return "***";
        String[] parts = email.split("@");
        String local = parts[0];
        String maskedLocal = local.length() > 2 ? local.substring(0, 2) + "***" : "***";
        return maskedLocal + "@" + parts[1];
    }
}