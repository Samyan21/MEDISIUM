package MEDISIUM;

import java.time.Instant;
import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RegistrationService {
    private static final String REGISTRATION_ACCOUNT_TYPE = RegistrationService.class.getName() + ".accountType";
    private static final String REGISTRATION_IDENTIFIER = RegistrationService.class.getName() + ".identifier";
    private static final String REGISTRATION_FULL_NAME = RegistrationService.class.getName() + ".fullName";
    private static final String REGISTRATION_PASSWORD_HASH = RegistrationService.class.getName() + ".passwordHash";
    private static final String REGISTRATION_HOSPITAL_DETAILS = RegistrationService.class.getName() + ".hospitalDetails";
    private static final String HASH = RegistrationService.class.getName() + ".codeHash";
    private static final String EXPIRES = RegistrationService.class.getName() + ".expires";
    private static final String ATTEMPTS = RegistrationService.class.getName() + ".attempts";
    private static final String RESEND_AFTER = RegistrationService.class.getName() + ".resendAfter";
    private static final String RESENDS = RegistrationService.class.getName() + ".resends";
    private static final String VERIFIED = RegistrationService.class.getName() + ".verified";
    private static final long CODE_LIFETIME_MS = 5 * 60 * 1000L;
    private static final long RESEND_WAIT_MS = 60 * 1000L;
    private static final int MAX_ATTEMPTS = 5;
    private static final int MAX_RESENDS = 3;
    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private final ApplicationUserRepository users;
    private final HospitalRegistrationRepository hospitalRegistrations;
    private final OtpDelivery delivery;
    private final OtpCodeGenerator codeGenerator;
    private final PasswordEncoder passwordEncoder;
    private final boolean consoleMode;
    private final boolean emailMode;

    @Autowired
    public RegistrationService(ApplicationUserRepository users, HospitalRegistrationRepository hospitalRegistrations,
            OtpDelivery delivery,
            OtpCodeGenerator codeGenerator, PasswordEncoder passwordEncoder,
            @Value("${medisium.otp.console-enabled:false}") boolean consoleEnabled,
            @Value("${medisium.otp.email-enabled:false}") boolean emailEnabled,
            @Value("${spring.profiles.active:default}") String activeProfiles) {
        this.users = users;
        this.hospitalRegistrations = hospitalRegistrations;
        this.delivery = delivery;
        this.codeGenerator = codeGenerator;
        this.passwordEncoder = passwordEncoder;
        this.emailMode = emailEnabled;
        boolean production = Arrays.stream(activeProfiles.split(","))
                .map(profile -> profile == null ? "" : profile.trim())
                .filter(profile -> !profile.isEmpty())
                .anyMatch(profile -> profile.equalsIgnoreCase("prod")
                        || profile.equalsIgnoreCase("production"));
        this.consoleMode = consoleEnabled && !emailEnabled && !production;
    }

    RegistrationService(ApplicationUserRepository users, OtpDelivery delivery,
            OtpCodeGenerator codeGenerator, PasswordEncoder passwordEncoder,
            boolean consoleEnabled, boolean emailEnabled, String activeProfiles) {
        this(users, null, delivery, codeGenerator, passwordEncoder, consoleEnabled, emailEnabled, activeProfiles);
    }

    public RequestStatus requestRegistrationOtp(HttpSession session, String accountType,
            String identifier, String fullName, String password, String confirmPassword) {
        return requestRegistrationOtp(session, accountType, identifier, fullName, password, confirmPassword, null);
    }

    /**
     * Always returns the same result so callers cannot probe registered
     * identifiers.
     */
    public RequestStatus requestRegistrationOtp(HttpSession session, String accountType,
            String identifier, String fullName, String password, String confirmPassword,
            HospitalRegistration.Details hospitalDetails) {
        if (session == null)
            return RequestStatus.INVALID_REQUEST;
        synchronized (session) {
            // Validate inputs
            if (accountType == null || (!"patient".equalsIgnoreCase(accountType) &&
                    !"hospital".equalsIgnoreCase(accountType))) {
                return RequestStatus.INVALID_REQUEST;
            }

            if (identifier == null || identifier.trim().isEmpty())
                return RequestStatus.INVALID_REQUEST;

            if (fullName == null || fullName.trim().isEmpty())
                return RequestStatus.INVALID_REQUEST;

            boolean hospital = "hospital".equalsIgnoreCase(accountType);
            if (hospital && (!EMAIL.matcher(identifier.trim()).matches() || !validHospitalDetails(hospitalDetails)))
                throw new InvalidRegistrationDetailsException();

            if (password == null || !password.equals(confirmPassword) || !isStrongPassword(password)) {
                throw new InvalidPasswordException();
            }

            // Normalize identifier
            String normalizedIdentifier = normalizeIdentifier(identifier);
            if (emailMode && !EMAIL.matcher(normalizedIdentifier).matches()) {
                throw new IllegalArgumentException("Email verification requires a valid email address.");
            }

            String normalizedAccountType = accountType.toLowerCase(Locale.ROOT);
            if (hasActiveRegistrationChallenge(session)) {
                return isSameRegistrationRequest(session, normalizedAccountType, normalizedIdentifier,
                        fullName.trim(), password, hospitalDetails)
                                ? RequestStatus.ALREADY_ACTIVE
                                : RequestStatus.ACTIVE_CHALLENGE_MISMATCH;
            }

            // Check if identifier already exists (but don't reveal which one).
            // The lookup is intentionally ignored to prevent user enumeration,
            // while completeRegistration still performs the real existence check.

            String code = codeGenerator.generate();
            long now = Instant.now().toEpochMilli();
            session.setMaxInactiveInterval(300);
            session.setAttribute(REGISTRATION_ACCOUNT_TYPE, normalizedAccountType);
            session.setAttribute(REGISTRATION_IDENTIFIER, normalizedIdentifier);
            session.setAttribute(REGISTRATION_FULL_NAME, fullName.trim());
            if (hospital) session.setAttribute(REGISTRATION_HOSPITAL_DETAILS, hospitalDetails);
            session.setAttribute(REGISTRATION_PASSWORD_HASH, passwordEncoder.encode(password));
            session.setAttribute(HASH, passwordEncoder.encode(code));
            session.setAttribute(EXPIRES, now + CODE_LIFETIME_MS);
            session.setAttribute(ATTEMPTS, 0);
            session.setAttribute(RESENDS, 0);
            session.setAttribute(RESEND_AFTER, now + RESEND_WAIT_MS);

            try {
                deliverRegistrationCode(normalizedIdentifier, code);
            } catch (RuntimeException deliveryFailure) {
                clearRegistrationSession(session);
                throw deliveryFailure;
            }
            return RequestStatus.SENT;
        }
    }

    private boolean isSameRegistrationRequest(HttpSession session, String accountType, String identifier,
            String fullName, String password, HospitalRegistration.Details hospitalDetails) {
        String currentPasswordHash = (String) session.getAttribute(REGISTRATION_PASSWORD_HASH);
        return accountType.equals(session.getAttribute(REGISTRATION_ACCOUNT_TYPE))
                && identifier.equals(session.getAttribute(REGISTRATION_IDENTIFIER))
                && fullName.equals(session.getAttribute(REGISTRATION_FULL_NAME))
                && currentPasswordHash != null && passwordEncoder.matches(password, currentPasswordHash)
                && Objects.equals(hospitalDetails, session.getAttribute(REGISTRATION_HOSPITAL_DETAILS));
    }

    private String normalizeIdentifier(String identifier) {
        String trimmed = identifier.trim();
        return EMAIL.matcher(trimmed).matches() ? trimmed.toLowerCase(Locale.ROOT) : trimmed;
    }

    public ResendResult resendRegistrationOtp(HttpSession session) {
        if (session == null)
            return new ResendResult(ResendStatus.EXPIRED, 0);
        synchronized (session) {
            if (!hasActiveRegistrationChallenge(session))
                return new ResendResult(ResendStatus.EXPIRED, 0);
            int resends = number(session, RESENDS);
            if (resends >= MAX_RESENDS)
                return new ResendResult(ResendStatus.LIMIT_REACHED, 0);
            long remaining = Math.max(0,
                    (numberLong(session, RESEND_AFTER) - Instant.now().toEpochMilli() + 999) / 1000);
            if (remaining > 0)
                return new ResendResult(ResendStatus.COOLDOWN, remaining);

            String accountType = (String) session.getAttribute(REGISTRATION_ACCOUNT_TYPE);
            String identifier = (String) session.getAttribute(REGISTRATION_IDENTIFIER);
            String fullName = (String) session.getAttribute(REGISTRATION_FULL_NAME);

            // Validate session data
            if (accountType == null || identifier == null || fullName == null) {
                clearRegistrationSession(session);
                return new ResendResult(ResendStatus.EXPIRED, 0);
            }

            session.setAttribute(RESENDS, resends + 1);
            issueCode(session);
            return new ResendResult(ResendStatus.SENT, RESEND_WAIT_MS / 1000);
        }
    }

    @Transactional
    public Completion completeRegistration(HttpSession session, String accountType) {
        if (session == null)
            return Completion.EXPIRED;
        synchronized (session) {
            if (!hasActiveRegistrationChallenge(session)) {
                clearRegistrationSession(session);
                return Completion.EXPIRED;
            }

            int attempts = number(session, ATTEMPTS);
            if (attempts >= MAX_ATTEMPTS) {
                clearRegistrationSession(session);
                return Completion.LOCKED;
            }

            String hash = (String) session.getAttribute(HASH);
            if (hash == null) {
                clearRegistrationSession(session);
                return Completion.EXPIRED;
            }

            // Note: We don't verify the OTP here - that's done in verifyRegistration method
            // This method assumes OTP has already been verified

            String identifier = (String) session.getAttribute(REGISTRATION_IDENTIFIER);
            String fullName = (String) session.getAttribute(REGISTRATION_FULL_NAME);
            String passwordHash = (String) session.getAttribute(REGISTRATION_PASSWORD_HASH);
            String normalizedAccountType = (String) session.getAttribute(REGISTRATION_ACCOUNT_TYPE);
            HospitalRegistration.Details hospitalDetails = (HospitalRegistration.Details) session
                    .getAttribute(REGISTRATION_HOSPITAL_DETAILS);

            if (identifier == null || fullName == null || normalizedAccountType == null || passwordHash == null) {
                clearRegistrationSession(session);
                return Completion.EXPIRED;
            }

            if (!Boolean.TRUE.equals(session.getAttribute(VERIFIED))) {
                return Completion.INVALID;
            }
            if (accountType == null || !normalizedAccountType.equalsIgnoreCase(accountType.trim())) {
                return Completion.INVALID;
            }
            // Check if account already exists (for real this time)
            boolean emailExists = EMAIL.matcher(identifier).matches()
                    && users.findByEmailIgnoreCase(identifier).isPresent();
            boolean usernameExists = users.findByUsernameIgnoreCase(identifier).isPresent();

            if (emailExists || (EMAIL.matcher(identifier).matches() && usernameExists)) {
                clearRegistrationSession(session);
                return Completion.EMAIL_EXISTS;
            }
            if (!EMAIL.matcher(identifier).matches() && usernameExists) {
                clearRegistrationSession(session);
                return Completion.MOBILE_EXISTS;
            }

            // Determine role based on account type
            UserRole role;
            if ("patient".equalsIgnoreCase(normalizedAccountType)) {
                role = UserRole.PATIENT;
            } else if ("hospital".equalsIgnoreCase(normalizedAccountType)) {
                // Public self-registration must never grant administrative privileges.
                // This least-privilege account stays disabled until an administrator approves it.
                role = UserRole.RECEPTIONIST;
                if (!validHospitalDetails(hospitalDetails)) {
                    clearRegistrationSession(session);
                    return Completion.INVALID;
                }
                if (hospitalRegistrations.existsByRegistrationNumberIgnoreCase(hospitalDetails.registrationNumber())) {
                    clearRegistrationSession(session);
                    return Completion.DUPLICATE_REGISTRATION;
                }
            } else {
                clearRegistrationSession(session);
                return Completion.EXPIRED;
            }

            // Create the user
            ApplicationUser user = new ApplicationUser(
                    identifier.toLowerCase(java.util.Locale.ROOT),
                    EMAIL.matcher(identifier).matches() ? identifier : null,
                    passwordHash,
                    role);
            user.setFullName(fullName.trim());

            // For hospital accounts, set as pending (disabled) until approved
            if ("hospital".equalsIgnoreCase(normalizedAccountType)) {
                user.setEnabled(false); // Pending approval
            } else {
                user.setEnabled(true); // Patient account is active immediately
            }

            ApplicationUser savedUser = users.save(user);
            if ("hospital".equalsIgnoreCase(normalizedAccountType)) {
                hospitalRegistrations.save(new HospitalRegistration(savedUser, hospitalDetails));
            }
            clearRegistrationSession(session);
            return Completion.SUCCESS;
        }
    }

    public VerificationResult verifyRegistration(HttpSession session, String submittedCode) {
        if (session == null) {
            return new VerificationResult(Status.EXPIRED, null, 0);
        }
        synchronized (session) {
            if (!hasActiveRegistrationChallenge(session)) {
                clearRegistrationSession(session);
                return new VerificationResult(Status.EXPIRED, null, 0);
            }

            int attempts = number(session, ATTEMPTS);
            if (attempts >= MAX_ATTEMPTS) {
                clearRegistrationSession(session);
                return new VerificationResult(Status.LOCKED, null, 0);
            }

            String hash = (String) session.getAttribute(HASH);
            if (submittedCode != null && passwordEncoder.matches(submittedCode.trim(), hash)) {
                // Keep the challenge until the account transaction completes.
                session.setAttribute(VERIFIED, Boolean.TRUE);
                return new VerificationResult(Status.SUCCESS, null, MAX_ATTEMPTS - attempts);
            }

            int updatedAttempts = attempts + 1;
            if (updatedAttempts >= MAX_ATTEMPTS) {
                clearRegistrationSession(session);
                return new VerificationResult(Status.LOCKED, null, 0);
            }
            session.setAttribute(ATTEMPTS, updatedAttempts);
            return new VerificationResult(Status.INVALID, null, MAX_ATTEMPTS - updatedAttempts);
        }
    }

    public boolean hasActiveRegistrationChallenge(HttpSession session) {
        if (session == null) {
            return false;
        }
        synchronized (session) {
            if (session.getAttribute(REGISTRATION_ACCOUNT_TYPE) == null
                    || session.getAttribute(HASH) == null) {
                return false;
            }
            if (numberLong(session, EXPIRES) <= Instant.now().toEpochMilli()) {
                clearRegistrationSession(session);
                return false;
            }
            return true;
        }
    }

    public String activeAccountType(HttpSession session) {
        if (!hasActiveRegistrationChallenge(session)) return null;
        return (String) session.getAttribute(REGISTRATION_ACCOUNT_TYPE);
    }

    public String activeIdentifierHint(HttpSession session) {
        if (!hasActiveRegistrationChallenge(session)) return null;
        String identifier = (String) session.getAttribute(REGISTRATION_IDENTIFIER);
        if (identifier == null) return null;
        if (EMAIL.matcher(identifier).matches()) {
            int at = identifier.indexOf('@');
            String local = identifier.substring(0, at);
            return (local.length() == 1 ? "*" : local.substring(0, 1) + "***") + identifier.substring(at);
        }
        String digits = identifier.replaceAll("\\D", "");
        return "***" + digits.substring(Math.max(0, digits.length() - Math.min(4, digits.length())));
    }

    public boolean isDevelopmentConsoleEnabled() {
        return consoleMode;
    }

    private void issueCode(HttpSession session) {
        String code = codeGenerator.generate();
        long now = Instant.now().toEpochMilli();
        session.setAttribute(HASH, passwordEncoder.encode(code));
        session.setAttribute(EXPIRES, now + CODE_LIFETIME_MS);
        session.setAttribute(ATTEMPTS, 0);
        session.setAttribute(RESEND_AFTER, now + RESEND_WAIT_MS);
        try {
            String identifier = (String) session.getAttribute(REGISTRATION_IDENTIFIER);
            deliverRegistrationCode(identifier, code);
        } catch (RuntimeException deliveryFailure) {
            clearRegistrationSession(session);
            throw deliveryFailure;
        }
    }

    private void deliverRegistrationCode(String identifier, String code) {
        if (emailMode) {
            delivery.deliverToEmailAddress(identifier, code);
        } else {
            delivery.deliver(identifier, code);
        }
    }

    void clearRegistrationSession(HttpSession session) {
        if (session == null)
            return;
        session.removeAttribute(REGISTRATION_ACCOUNT_TYPE);
        session.removeAttribute(REGISTRATION_IDENTIFIER);
        session.removeAttribute(REGISTRATION_FULL_NAME);
        session.removeAttribute(REGISTRATION_PASSWORD_HASH);
        session.removeAttribute(REGISTRATION_HOSPITAL_DETAILS);
        session.removeAttribute(HASH);
        session.removeAttribute(EXPIRES);
        session.removeAttribute(ATTEMPTS);
        session.removeAttribute(RESEND_AFTER);
        session.removeAttribute(RESENDS);
        session.removeAttribute(VERIFIED);
    }

    private long numberLong(HttpSession session, String key) {
        Object value = session.getAttribute(key);
        return value instanceof Number number ? number.longValue() : 0;
    }

    private int number(HttpSession session, String key) {
        Object value = session.getAttribute(key);
        return value instanceof Number number ? number.intValue() : 0;
    }

    private boolean isStrongPassword(String password) {
        return password != null && password.length() >= 12 && password.length() <= 128
                && password.matches(".*[A-Z].*") && password.matches(".*[a-z].*")
                && password.matches(".*[0-9].*");
    }

    private boolean validHospitalDetails(HospitalRegistration.Details details) {
        if (details == null) return false;
        return hasText(details.hospitalName(), 160) && hasText(details.contactName(), 120)
                && hasText(details.contactPhone(), 32) && hasText(details.facilityType(), 40)
                && hasText(details.registrationNumber(), 80) && hasText(details.addressLine(), 200)
                && hasText(details.city(), 100) && hasText(details.state(), 100)
                && hasText(details.postalCode(), 20)
                && (details.website() == null || details.website().isBlank() || details.website().length() <= 200);
    }

    private boolean hasText(String value, int maximumLength) {
        return value != null && !value.isBlank() && value.trim().length() <= maximumLength;
    }

    public static final class InvalidRegistrationDetailsException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    public enum Status {
        SUCCESS, INVALID, EXPIRED, LOCKED
    }

    public enum RequestStatus {
        SENT, ALREADY_ACTIVE, ACTIVE_CHALLENGE_MISMATCH, INVALID_REQUEST
    }

    public enum ResendStatus {
        SENT, COOLDOWN, LIMIT_REACHED, EXPIRED
    }

    public record VerificationResult(Status status, Object authentication, int attemptsRemaining) {
    }

    public record ResendResult(ResendStatus status, long secondsRemaining) {
    }

    public enum Completion {
        SUCCESS, EMAIL_EXISTS, MOBILE_EXISTS, DUPLICATE_REGISTRATION, INVALID, EXPIRED, LOCKED
    }

    public static final class InvalidPasswordException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
}
