package MEDISIUM;

import java.time.Year;
import java.util.Arrays;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import jakarta.annotation.PostConstruct;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/** Sends OTPs through SMTP when enabled, with Brevo REST API fallback and opt-in local console delivery mode. */
@Component
public class DevelopmentOtpDelivery implements OtpDelivery {
    private static final Logger logger = LoggerFactory.getLogger(DevelopmentOtpDelivery.class);

    private final boolean consoleEnabled;
    private final boolean productionProfile;
    private final boolean emailEnabled;
    private final String fromAddress;
    private final ApplicationUserRepository users;
    private final JavaMailSender mailSender;
    private final BrevoOtpDelivery brevoDelivery;
    private final boolean brevoAvailable;

    @Value("${spring.mail.host:}")
    private String smtpHost;
    @Value("${spring.mail.username:}")
    private String smtpUsername;
    @Value("${spring.mail.password:}")
    private String smtpPassword;
    @Value("${spring.mail.properties.mail.smtp.auth:true}")
    private boolean smtpAuthenticationRequired;

    public DevelopmentOtpDelivery(
            @Value("${medisium.otp.console-enabled:false}") boolean consoleEnabled,
            @Value("${spring.profiles.active:default}") String activeProfiles,
            @Value("${medisium.otp.email-enabled:false}") boolean emailEnabled,
            @Value("${medisium.otp.from:}") String fromAddress,
            ApplicationUserRepository users,
            ObjectProvider<JavaMailSender> mailSenders,
            BrevoOtpDelivery brevoDelivery) {
        this.consoleEnabled = consoleEnabled;
        String normalizedProfiles = activeProfiles == null ? "" : activeProfiles;
        this.productionProfile = Arrays.stream(normalizedProfiles.split(","))
                .map(profile -> profile == null ? "" : profile.trim())
                .anyMatch(profile -> profile.equalsIgnoreCase("prod")
                        || profile.equalsIgnoreCase("production"));
        this.emailEnabled = emailEnabled;
        this.fromAddress = fromAddress;
        this.users = users;
        this.mailSender = mailSenders.getIfAvailable();
        this.brevoDelivery = brevoDelivery;
        // Check Brevo availability via both Spring property and system environment variable
        String envBrevoKey = System.getenv("BREVO_API_KEY");
        this.brevoAvailable = brevoDelivery.isEnabled() || (envBrevoKey != null && !envBrevoKey.isBlank() && !envBrevoKey.contains("replace-with"));
    }

    @PostConstruct
    void validateProductionConfiguration() {
        logOtpConfiguration();
        if (productionProfile && !isOtpConfigured()) {
            throw new IllegalStateException(
                    "Production OTP requires a valid email transport. Configure MEDISIUM_OTP_FROM, MEDISIUM_MAIL_HOST, and authenticated SMTP credentials, OR set BREVO_API_KEY for REST API delivery.");
        }
    }

    private void logOtpConfiguration() {
        String activeProfiles = System.getProperty("spring.profiles.active", "default");
        boolean otpEmailEnabled = emailEnabled || brevoAvailable; // enabled if explicitly true or Brevo configured
        int brevoKeyLength = brevoAvailable ? brevoDelivery.getApiKeyForLogging().length() : 0;
        String brevoSenderEmail = brevoDelivery.isEnabled() ? brevoDelivery.getSenderEmail() : "N/A";
        boolean otpConfigured = isOtpConfigured();

        logger.info("OTP Configuration: activeProfiles={}, otpEmailEnabled={}, brevoKeyLength={}, brevoSenderEmail={}, otpConfigured={}",
                activeProfiles, otpEmailEnabled, brevoKeyLength, brevoSenderEmail, otpConfigured);
    }

    /**
     * Check if OTP delivery is configured (Brevo available, or SMTP configured, or console in dev).
     */
    private boolean isOtpConfigured() {
        if (brevoAvailable) {
            return true; // Brevo configured - works without SMTP
        }
        if (emailEnabled && smtpConfigured()) {
            return true; // SMTP configured
        }
        if (!productionProfile && consoleEnabled) {
            return true; // Console mode in development
        }
        return false;
    }

    /**
     * Check if SMTP transport is configured.
     */
    private boolean smtpConfigured() {
        return mailSender != null && !blank(smtpHost) && !isPlaceholder(smtpHost)
                && validEmailAddress(fromAddress) && !isExampleAddress(fromAddress)
                && (!productionProfile || !isNonDeliverableAddress(fromAddress))
                && (!smtpAuthenticationRequired
                        || (!blank(smtpUsername) && !isPlaceholder(smtpUsername)
                                && !blank(smtpPassword) && !isPlaceholder(smtpPassword)));
    }

    /**
     * Check if we should use Brevo exclusively (prod profile with Brevo enabled).
     * In this case, we never fall back to SMTP even if SMTP appears configured.
     */
    private boolean useBrevoExclusively() {
        return productionProfile && brevoAvailable;
    }

    /**
     * Check if Brevo should be used for email delivery (when Brevo is configured and email is not explicitly disabled).
     * This allows OTP delivery to work in prod without SMTP when BREVO_API_KEY is set.
     */
    private boolean useBrevoForEmail() {
        return brevoAvailable && !isEmailExplicitlyDisabled();
    }

    /**
     * Check if email delivery is explicitly disabled (MEDISIUM_OTP_EMAIL_ENABLED=false).
     */
    private boolean isEmailExplicitlyDisabled() {
        String emailEnabledProp = System.getProperty("medisium.otp.email-enabled");
        String emailEnabledEnv = System.getenv("MEDISIUM_OTP_EMAIL_ENABLED");
        // Check system property first, then environment variable
        String value = (emailEnabledProp != null && !emailEnabledProp.isBlank()) ? emailEnabledProp : emailEnabledEnv;
        return "false".equalsIgnoreCase(value);
    }

    @Override
    public void deliver(String username, String code) {
        // In prod with Brevo enabled, use Brevo exclusively - no SMTP fallback
        if (useBrevoExclusively()) {
            deliverViaBrevo(username, code);
            return;
        }

        // When email delivery is enabled and Brevo is configured, use Brevo (works in prod without SMTP)
        if (useBrevoForEmail()) {
            deliverViaBrevo(username, code);
            return;
        }

        if (emailEnabled) {
            deliverByEmail(username, code);
            return;
        }
        if (brevoDelivery.isEnabled()) {
            // Try Brevo REST API delivery
            String recipient = users.findByUsernameIgnoreCase(username)
                    .map(ApplicationUser::getEmail)
                    .orElse(null);
            if (recipient != null && !recipient.isBlank()) {
                if (brevoDelivery.sendOtp(recipient, code)) {
                    return;
                }
                logger.warn("Brevo delivery failed, falling back to console");
            }
        }
        if (!isConsoleEnabled()) {
            throw new IllegalStateException(
                    "OTP delivery is not configured. Configure SMTP for email, set BREVO_API_KEY for REST API, or enable local console delivery for development.");
        }
        logger.info("Development-only MediSium verification code for user {}: {} (expires in 5 minutes)", username, code);

        // Write OTP to file for development debugging
        try {
            Path logDir = Path.of("logs");
            if (!Files.exists(logDir)) {
                Files.createDirectories(logDir);
            }
            Files.writeString(logDir.resolve("otp-debug.txt"), "OTP for " + username + ": " + code + " (expires in 5 minutes)");
        } catch (IOException e) {
            logger.warn("Could not write OTP to debug file", e);
        }
    }

    /**
     * Deliver OTP via Brevo exclusively (used in prod when Brevo is configured).
     * Throws exception if Brevo fails - no fallback to SMTP or console.
     */
    private void deliverViaBrevo(String username, String code) {
        String recipient = users.findByUsernameIgnoreCase(username)
                .map(ApplicationUser::getEmail)
                .orElse(null);
        if (recipient == null || recipient.isBlank()) {
            throw new IllegalStateException("User has no email address configured for Brevo OTP delivery");
        }
        if (!brevoDelivery.sendOtp(recipient, code)) {
            throw new IllegalStateException("Brevo OTP delivery failed for user " + username);
        }
    }

    @Override
    public boolean isConsoleEnabled() {
        return consoleEnabled && !emailEnabled && !brevoDelivery.isEnabled() && !productionProfile;
    }

    @Override
    public void deliverToEmailAddress(String emailAddress, String code) {
        if (!validEmailAddress(emailAddress) || isExampleAddress(emailAddress)
                || (productionProfile && isNonDeliverableAddress(emailAddress))) {
            throw new IllegalStateException("Use a valid email address for verification.");
        }

        // In prod with Brevo enabled, use Brevo exclusively - no SMTP fallback
        if (useBrevoExclusively()) {
            if (brevoDelivery.sendOtp(emailAddress.trim(), code)) {
                return;
            }
            throw new IllegalStateException("Brevo OTP delivery failed for " + emailAddress);
        }

        // When email delivery is enabled and Brevo is configured, use Brevo (works in prod without SMTP)
        if (useBrevoForEmail()) {
            if (brevoDelivery.sendOtp(emailAddress.trim(), code)) {
                return;
            }
            throw new IllegalStateException("Brevo OTP delivery failed for " + emailAddress);
        }

        // Try SMTP first if configured
        if (emailEnabled && emailTransportConfigured()) {
            sendEmail(emailAddress.trim(), code);
            return;
        }

        // Try Brevo REST API as fallback
        if (brevoDelivery.isEnabled()) {
            if (brevoDelivery.sendOtp(emailAddress.trim(), code)) {
                return;
            }
            logger.warn("Brevo delivery failed for {}", emailAddress);
        }

        throw new IllegalStateException(
                "Email OTP is not configured. Configure a valid sender and SMTP transport, or set BREVO_API_KEY for REST API delivery.");
    }

    private void deliverByEmail(String username, String code) {
        if (!emailTransportConfigured()) {
            throw new IllegalStateException(
                    "Email OTP is enabled, but SMTP host, sender, or required authentication credentials are missing or invalid");
        }

        ApplicationUser user = users.findByUsernameIgnoreCase(username)
                .orElseThrow(() -> new IllegalStateException("Add an email address to this account before signing in"));
        String recipient = user.getEmail();
        if (!validEmailAddress(recipient) || isExampleAddress(recipient)
                || (productionProfile && isNonDeliverableAddress(recipient))) {
            throw new IllegalStateException("Add a valid email address to this account before signing in");
        }

        sendEmail(recipient.trim(), code);
    }

    private void sendEmail(String recipient, String code) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            if (message == null) {
                throw new IllegalStateException("Could not create the OTP email message");
            }
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(fromAddress);
            helper.setTo(recipient);
            helper.setSubject("MediSium verification code");
            helper.setText(plainText(code), htmlText(code));
            mailSender.send(message);
        } catch (MessagingException e) {
            throw new IllegalStateException("Could not prepare the OTP email message", e);
        }
    }

    private boolean emailTransportConfigured() {
        // Check if SMTP is configured
        boolean smtpConfigured = emailEnabled && mailSender != null && !blank(smtpHost) && !isPlaceholder(smtpHost)
                && validEmailAddress(fromAddress) && !isExampleAddress(fromAddress)
                && (!productionProfile || !isNonDeliverableAddress(fromAddress))
                && (!smtpAuthenticationRequired
                        || (!blank(smtpUsername) && !isPlaceholder(smtpUsername)
                                && !blank(smtpPassword) && !isPlaceholder(smtpPassword)));

        // Also consider Brevo as a valid transport
        return smtpConfigured || brevoDelivery.isEnabled();
    }

    private boolean isNonDeliverableAddress(String value) {
        if (!validEmailAddress(value)) return true;
        String domain = parseAddress(value).toLowerCase(java.util.Locale.ROOT);
        domain = domain.substring(domain.lastIndexOf('@') + 1);
        return domain.equals("test") || domain.endsWith(".test")
                || domain.equals("invalid") || domain.endsWith(".invalid")
                || domain.equals("localhost") || domain.endsWith(".localhost");
    }

    private boolean validEmailAddress(String value) {
        if (blank(value)) return false;
        try {
            InternetAddress[] addresses = InternetAddress.parse(value, true);
            if (addresses.length != 1 || addresses[0].isGroup() || blank(addresses[0].getAddress())) return false;
            addresses[0].validate();
            return true;
        } catch (AddressException invalidAddress) {
            return false;
        }
    }

    private boolean isExampleAddress(String value) {
        if (!validEmailAddress(value)) return true;
        String address = parseAddress(value).toLowerCase(java.util.Locale.ROOT);
        String domain = address.substring(address.lastIndexOf('@') + 1);
        return domain.equals("example.com") || domain.endsWith(".example.com")
                || domain.equals("example.net") || domain.endsWith(".example.net")
                || domain.equals("example.org") || domain.endsWith(".example.org")
                || domain.equals("example.invalid");
    }

    private String parseAddress(String value) {
        try {
            return InternetAddress.parse(value, true)[0].getAddress();
        } catch (AddressException invalidAddress) {
            return "";
        }
    }

    private boolean isPlaceholder(String value) {
        String normalized = value == null ? "" : value.trim().toLowerCase(java.util.Locale.ROOT);
        return normalized.isEmpty() || normalized.contains("replace-with")
                || normalized.contains("smtp.example.") || normalized.equals("example.com");
    }

    private String plainText(String code) {
        return """
                MediSium verification code

                You requested a one-time code for sign-in, registration, or password recovery.

                Your code: %s

                This code expires in 5 minutes. Do not share it with anyone. If you did not request it, ignore this email.

                © %d MediSium. All rights reserved.
                """.formatted(code, Year.now().getValue());
    }

    private String htmlText(String code) {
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

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
