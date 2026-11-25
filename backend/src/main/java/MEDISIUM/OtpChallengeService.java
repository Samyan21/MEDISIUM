package MEDISIUM;

import java.time.Instant;
import java.util.Arrays;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import jakarta.servlet.http.HttpSession;

@Service
public class OtpChallengeService {
    private static final String AUTH_ATTRIBUTE = OtpChallengeService.class.getName() + ".pendingAuthentication";
    private static final String CODE_HASH_ATTRIBUTE = OtpChallengeService.class.getName() + ".codeHash";
    private static final String EXPIRES_ATTRIBUTE = OtpChallengeService.class.getName() + ".expiresAt";
    private static final String ATTEMPTS_ATTRIBUTE = OtpChallengeService.class.getName() + ".attempts";
    private static final String RESEND_AFTER_ATTRIBUTE = OtpChallengeService.class.getName() + ".resendAfter";
    private static final String RESEND_COUNT_ATTRIBUTE = OtpChallengeService.class.getName() + ".resendCount";

    private static final long LIFETIME_SECONDS = 300;
    private static final long RESEND_COOLDOWN_SECONDS = 60;
    private static final int MAX_ATTEMPTS = 5;
    private static final int MAX_RESENDS = 3;

    private final PasswordEncoder passwordEncoder;
    private final OtpCodeGenerator codeGenerator;
    private final OtpDelivery delivery;
    private final boolean consoleDeliveryEnabled;
    private final boolean productionProfile;

    public OtpChallengeService(PasswordEncoder passwordEncoder, OtpCodeGenerator codeGenerator,
            OtpDelivery delivery,
            @Value("${medisium.otp.console-enabled:false}") boolean consoleDeliveryEnabled,
            @Value("${medisium.otp.email-enabled:false}") boolean emailDeliveryEnabled,
            @Value("${spring.profiles.active:default}") String activeProfiles) {
        this.passwordEncoder = passwordEncoder;
        this.codeGenerator = codeGenerator;
        this.delivery = delivery;
        this.consoleDeliveryEnabled = consoleDeliveryEnabled && !emailDeliveryEnabled;
        this.productionProfile = Arrays.stream(activeProfiles == null ? new String[0] : activeProfiles.split(","))
                .map(profile -> profile == null ? "" : profile.trim())
                .anyMatch(profile -> profile.equalsIgnoreCase("prod")
                        || profile.equalsIgnoreCase("production"));
    }

    public void issue(HttpSession session, Authentication authentication) {
        synchronized (session) {
            session.setAttribute(AUTH_ATTRIBUTE, authentication);
            session.setAttribute(RESEND_COUNT_ATTRIBUTE, 0);
            try {
                sendFreshCode(session);
            } catch (RuntimeException deliveryFailure) {
                clear(session);
                throw deliveryFailure;
            }
        }
    }

    public VerificationResult verify(HttpSession session, String submittedCode) {
        if (session == null) {
            return new VerificationResult(Status.EXPIRED, null, 0);
        }
        synchronized (session) {
            if (!hasActiveChallenge(session)) {
                clear(session);
                return new VerificationResult(Status.EXPIRED, null, 0);
            }

            int attempts = numberAttribute(session, ATTEMPTS_ATTRIBUTE);
            if (attempts >= MAX_ATTEMPTS) {
                clear(session);
                return new VerificationResult(Status.LOCKED, null, 0);
            }

            String hash = (String) session.getAttribute(CODE_HASH_ATTRIBUTE);
            if (submittedCode != null && passwordEncoder.matches(submittedCode.trim(), hash)) {
                Authentication authentication = (Authentication) session.getAttribute(AUTH_ATTRIBUTE);
                clear(session);
                return new VerificationResult(Status.SUCCESS, authentication, MAX_ATTEMPTS - attempts);
            }

            int updatedAttempts = attempts + 1;
            if (updatedAttempts >= MAX_ATTEMPTS) {
                clear(session);
                return new VerificationResult(Status.LOCKED, null, 0);
            }
            session.setAttribute(ATTEMPTS_ATTRIBUTE, updatedAttempts);
            return new VerificationResult(Status.INVALID, null, MAX_ATTEMPTS - updatedAttempts);
        }
    }

    public ResendResult resend(HttpSession session) {
        if (session == null) {
            return new ResendResult(ResendStatus.EXPIRED, 0);
        }
        synchronized (session) {
            if (!hasActiveChallenge(session)) {
                clear(session);
                return new ResendResult(ResendStatus.EXPIRED, 0);
            }

            int resendCount = numberAttribute(session, RESEND_COUNT_ATTRIBUTE);
            if (resendCount >= MAX_RESENDS) {
                return new ResendResult(ResendStatus.LIMIT_REACHED, 0);
            }

            long nextAllowed = longAttribute(session, RESEND_AFTER_ATTRIBUTE);
            long remainingSeconds = Math.max(0, (nextAllowed - Instant.now().toEpochMilli() + 999) / 1000);
            if (remainingSeconds > 0) {
                return new ResendResult(ResendStatus.COOLDOWN, remainingSeconds);
            }

            session.setAttribute(RESEND_COUNT_ATTRIBUTE, resendCount + 1);
            try {
                sendFreshCode(session);
            } catch (RuntimeException deliveryFailure) {
                clear(session);
                throw deliveryFailure;
            }
            return new ResendResult(ResendStatus.SENT, RESEND_COOLDOWN_SECONDS);
        }
    }

    public boolean hasActiveChallenge(HttpSession session) {
        if (session == null) {
            return false;
        }
        synchronized (session) {
            if (session.getAttribute(AUTH_ATTRIBUTE) == null
                    || session.getAttribute(CODE_HASH_ATTRIBUTE) == null) {
                return false;
            }
            if (longAttribute(session, EXPIRES_ATTRIBUTE) <= Instant.now().toEpochMilli()) {
                clear(session);
                return false;
            }
            return true;
        }
    }

    public boolean isDevelopmentConsoleEnabled() {
        return consoleDeliveryEnabled && !productionProfile;
    }

    private void sendFreshCode(HttpSession session) {
        String code = codeGenerator.generate();
        long now = Instant.now().toEpochMilli();
        session.setAttribute(CODE_HASH_ATTRIBUTE, passwordEncoder.encode(code));
        session.setAttribute(EXPIRES_ATTRIBUTE, now + LIFETIME_SECONDS * 1000);
        session.setAttribute(ATTEMPTS_ATTRIBUTE, 0);
        session.setAttribute(RESEND_AFTER_ATTRIBUTE, now + RESEND_COOLDOWN_SECONDS * 1000);
        delivery.deliver(((Authentication) session.getAttribute(AUTH_ATTRIBUTE)).getName(), code);
    }

    private int numberAttribute(HttpSession session, String key) {
        Object value = session.getAttribute(key);
        return value instanceof Number number ? number.intValue() : 0;
    }

    private long longAttribute(HttpSession session, String key) {
        Object value = session.getAttribute(key);
        return value instanceof Number number ? number.longValue() : 0;
    }

    private void clear(HttpSession session) {
        if (session == null)
            return;
        session.removeAttribute(AUTH_ATTRIBUTE);
        session.removeAttribute(CODE_HASH_ATTRIBUTE);
        session.removeAttribute(EXPIRES_ATTRIBUTE);
        session.removeAttribute(ATTEMPTS_ATTRIBUTE);
        session.removeAttribute(RESEND_AFTER_ATTRIBUTE);
        session.removeAttribute(RESEND_COUNT_ATTRIBUTE);
    }

    public enum Status {
        SUCCESS, INVALID, EXPIRED, LOCKED
    }

    public enum ResendStatus {
        SENT, COOLDOWN, LIMIT_REACHED, EXPIRED
    }

    public record VerificationResult(Status status, Authentication authentication, int attemptsRemaining) {
    }

    public record ResendResult(ResendStatus status, long secondsRemaining) {
    }
}
