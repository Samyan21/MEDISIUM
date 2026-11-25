package MEDISIUM;

import java.time.Instant;
import java.util.Arrays;
import java.util.regex.Pattern;

import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PasswordResetService {
    private static final String USERNAME = PasswordResetService.class.getName() + ".username";
    private static final String HASH = PasswordResetService.class.getName() + ".codeHash";
    private static final String EXPIRES = PasswordResetService.class.getName() + ".expires";
    private static final String ATTEMPTS = PasswordResetService.class.getName() + ".attempts";
    private static final String RESEND_AFTER = PasswordResetService.class.getName() + ".resendAfter";
    private static final String RESENDS = PasswordResetService.class.getName() + ".resends";
    private static final long CODE_LIFETIME_MS = 5 * 60 * 1000L;
    private static final long RESEND_WAIT_MS = 60 * 1000L;
    private static final int MAX_ATTEMPTS = 5;
    private static final int MAX_RESENDS = 3;
    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private final ApplicationUserRepository users;
    private final OtpDelivery delivery;
    private final OtpCodeGenerator codeGenerator;
    private final PasswordEncoder passwordEncoder;
    private final boolean consoleMode;

    public PasswordResetService(ApplicationUserRepository users, OtpDelivery delivery,
            OtpCodeGenerator codeGenerator, PasswordEncoder passwordEncoder,
            @Value("${medisium.otp.console-enabled:false}") boolean consoleEnabled,
            @Value("${medisium.otp.email-enabled:false}") boolean emailEnabled,
            @Value("${spring.profiles.active:default}") String activeProfiles) {
        this.users = users;
        this.delivery = delivery;
        this.codeGenerator = codeGenerator;
        this.passwordEncoder = passwordEncoder;
        boolean production = Arrays.stream(activeProfiles.split(","))
                .map(profile -> profile == null ? "" : profile.trim())
                .anyMatch(profile -> profile.equalsIgnoreCase("prod") || profile.equalsIgnoreCase("production"));
        this.consoleMode = consoleEnabled && !emailEnabled && !production;
    }

    /**
     * Always returns the same request result so callers cannot probe registered
     * usernames.
     */
    public void request(HttpSession session, String identifier) {
        if (session == null)
            return;
        synchronized (session) {
            if (hasActiveChallenge(session))
                return;
            if (identifier == null || identifier.trim().length() > 254)
                return;
            ApplicationUser user = findEnabledAccount(identifier);
            if (user == null)
                return;
            String code = codeGenerator.generate();
            long now = Instant.now().toEpochMilli();
            session.setMaxInactiveInterval(300);
            session.setAttribute(USERNAME, user.getUsername());
            session.setAttribute(HASH, passwordEncoder.encode(code));
            session.setAttribute(EXPIRES, now + CODE_LIFETIME_MS);
            session.setAttribute(ATTEMPTS, 0);
            session.setAttribute(RESENDS, 0);
            session.setAttribute(RESEND_AFTER, now + RESEND_WAIT_MS);
            try {
                delivery.deliver(user.getUsername(), code);
            } catch (RuntimeException deliveryFailure) {
                clear(session);
            }
        }
    }

    public ResendResult resend(HttpSession session) {
        if (session == null)
            return new ResendResult(ResendStatus.EXPIRED, 0);
        synchronized (session) {
            if (!hasActiveChallenge(session))
                return new ResendResult(ResendStatus.EXPIRED, 0);
            int resends = number(session, RESENDS);
            if (resends >= MAX_RESENDS)
                return new ResendResult(ResendStatus.LIMIT_REACHED, 0);
            long remaining = Math.max(0,
                    (numberLong(session, RESEND_AFTER) - Instant.now().toEpochMilli() + 999) / 1000);
            if (remaining > 0)
                return new ResendResult(ResendStatus.COOLDOWN, remaining);
            ApplicationUser user = users.findByUsernameIgnoreCase((String) session.getAttribute(USERNAME))
                    .filter(account -> account != null && account.isEnabled())
                    .orElse(null);
            if (user == null) {
                clear(session);
                return new ResendResult(ResendStatus.EXPIRED, 0);
            }
            session.setAttribute(RESENDS, resends + 1);
            if (!issueCode(session, user))
                return new ResendResult(ResendStatus.EXPIRED, 0);
            return new ResendResult(ResendStatus.SENT, RESEND_WAIT_MS / 1000);
        }
    }

    @Transactional
    public Completion complete(HttpSession session, String code, String newPassword) {
        if (!strongPassword(newPassword))
            return Completion.INVALID_PASSWORD;
        if (session == null)
            return Completion.EXPIRED;
        synchronized (session) {
            if (!hasActiveChallenge(session)) {
                clear(session);
                return Completion.EXPIRED;
            }
            int attempts = number(session, ATTEMPTS);
            if (attempts >= MAX_ATTEMPTS) {
                clear(session);
                return Completion.LOCKED;
            }
            String hash = (String) session.getAttribute(HASH);
            if (code == null || !passwordEncoder.matches(code.trim(), hash)) {
                int remaining = attempts + 1;
                if (remaining >= MAX_ATTEMPTS) {
                    clear(session);
                    return Completion.LOCKED;
                }
                session.setAttribute(ATTEMPTS, remaining);
                return Completion.INVALID;
            }
            String username = (String) session.getAttribute(USERNAME);
            ApplicationUser user = users.findByUsernameIgnoreCase(username)
                    .filter(account -> account != null && account.isEnabled())
                    .orElse(null);
            if (user == null) {
                clear(session);
                return Completion.EXPIRED;
            }
            user.setPasswordHash(passwordEncoder.encode(newPassword));
            users.save(user);
            clear(session);
            return Completion.SUCCESS;
        }
    }

    public boolean hasActiveChallenge(HttpSession session) {
        if (session == null || session.getAttribute(USERNAME) == null || session.getAttribute(HASH) == null)
            return false;
        if (numberLong(session, EXPIRES) <= Instant.now().toEpochMilli()) {
            clear(session);
            return false;
        }
        return true;
    }

    public boolean isDevelopmentConsoleMode() {
        return consoleMode;
    }

    private boolean issueCode(HttpSession session, ApplicationUser user) {
        String code = codeGenerator.generate();
        long now = Instant.now().toEpochMilli();
        session.setAttribute(HASH, passwordEncoder.encode(code));
        session.setAttribute(EXPIRES, now + CODE_LIFETIME_MS);
        session.setAttribute(ATTEMPTS, 0);
        session.setAttribute(RESEND_AFTER, now + RESEND_WAIT_MS);
        try {
            delivery.deliver(user.getUsername(), code);
            return true;
        } catch (RuntimeException deliveryFailure) {
            clear(session);
            return false;
        }
    }

    private ApplicationUser findEnabledAccount(String identifier) {
        if (identifier == null || identifier.isBlank())
            return null;
        String query = identifier.trim();
        var user = EMAIL.matcher(query).matches()
                ? users.findByEmailIgnoreCase(query)
                : users.findByUsernameIgnoreCase(query);
        return user.filter(account -> account != null && account.isEnabled())
                .filter(account -> consoleMode || (account.getEmail() != null && !account.getEmail().isBlank()))
                .orElse(null);
    }

    private boolean strongPassword(String password) {
        return password != null && password.length() >= 12 && password.length() <= 128
                && password.matches(".*[A-Z].*") && password.matches(".*[a-z].*")
                && password.matches(".*[0-9].*");
    }

    private int number(HttpSession session, String key) {
        Object value = session.getAttribute(key);
        return value instanceof Number numeric ? numeric.intValue() : 0;
    }

    private long numberLong(HttpSession session, String key) {
        Object value = session.getAttribute(key);
        return value instanceof Number numeric ? numeric.longValue() : 0;
    }

    private void clear(HttpSession session) {
        for (String key : new String[] { USERNAME, HASH, EXPIRES, ATTEMPTS, RESEND_AFTER, RESENDS }) {
            session.removeAttribute(key);
        }
    }

    public enum Completion {
        SUCCESS, INVALID, INVALID_PASSWORD, EXPIRED, LOCKED
    }

    public enum ResendStatus {
        SENT, COOLDOWN, LIMIT_REACHED, EXPIRED
    }

    public record ResendResult(ResendStatus status, long secondsRemaining) {
    }
}
