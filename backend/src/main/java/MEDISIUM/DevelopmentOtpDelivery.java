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

/** Sends OTPs through SMTP when enabled, with an opt-in local console delivery mode. */
@Component
public class DevelopmentOtpDelivery implements OtpDelivery {
    private static final Logger logger = LoggerFactory.getLogger(DevelopmentOtpDelivery.class);

    private final boolean consoleEnabled;
    private final boolean productionProfile;
    private final boolean emailEnabled;
    private final String fromAddress;
    private final ApplicationUserRepository users;
    private final JavaMailSender mailSender;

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
            ObjectProvider<JavaMailSender> mailSenders) {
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
    }

    @PostConstruct
    void validateProductionConfiguration() {
        if (productionProfile && !emailTransportConfigured()) {
            throw new IllegalStateException(
                    "Production OTP requires a valid MEDISIUM_OTP_FROM, MEDISIUM_MAIL_HOST, and authenticated SMTP credentials when SMTP authentication is enabled");
        }
    }

    @Override
    public void deliver(String username, String code) {
        if (emailEnabled) {
            deliverByEmail(username, code);
            return;
        }
        if (!isConsoleEnabled()) {
            throw new IllegalStateException(
                    "OTP delivery is not configured. Configure SMTP for email or enable local console delivery for development.");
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

    @Override
    public boolean isConsoleEnabled() {
        return consoleEnabled && !emailEnabled && !productionProfile;
    }

    @Override
    public void deliverToEmailAddress(String emailAddress, String code) {
        if (!emailEnabled || !emailTransportConfigured()) {
            throw new IllegalStateException(
                    "Email OTP is not configured. Configure a valid sender and SMTP transport before requesting a code.");
        }
        if (!validEmailAddress(emailAddress) || isExampleAddress(emailAddress)
                || (productionProfile && isNonDeliverableAddress(emailAddress))) {
            throw new IllegalStateException("Use a valid email address for verification.");
        }
        sendEmail(emailAddress.trim(), code);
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
        return emailEnabled && mailSender != null && !blank(smtpHost) && !isPlaceholder(smtpHost)
                && validEmailAddress(fromAddress) && !isExampleAddress(fromAddress)
                && (!productionProfile || !isNonDeliverableAddress(fromAddress))
                && (!smtpAuthenticationRequired
                        || (!blank(smtpUsername) && !isPlaceholder(smtpUsername)
                                && !blank(smtpPassword) && !isPlaceholder(smtpPassword)));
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
