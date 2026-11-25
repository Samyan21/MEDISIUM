package MEDISIUM;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class OtpChallengeServiceTests {
    private static final String CODE = "083417";

    private PasswordEncoder passwordEncoder;
    private OtpDelivery delivery;
    private OtpChallengeService service;
    private AuthenticationStubCodeGenerator generator;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        delivery = mock(OtpDelivery.class);
        generator = new AuthenticationStubCodeGenerator();
        service = new OtpChallengeService(passwordEncoder, generator, delivery, true, false, "default");
    }

    @Test
    void codeIsDeliveredButOnlyItsHashIsStoredAndItCanBeConsumedOnce() {
        MockHttpSession session = new MockHttpSession();
        service.issue(session, hospitalAuthentication());

        verify(delivery).deliver("admin", CODE);
        assertTrue(service.hasActiveChallenge(session));
        for (String name : java.util.Collections.list(session.getAttributeNames())) {
            assertNotEquals(CODE, session.getAttribute(name), "OTP must not be stored in plaintext in the session");
        }

        OtpChallengeService.VerificationResult result = service.verify(session, CODE);
        assertEquals(OtpChallengeService.Status.SUCCESS, result.status());
        assertNotNull(result.authentication());
        assertFalse(service.hasActiveChallenge(session));
        assertEquals(OtpChallengeService.Status.EXPIRED, service.verify(session, CODE).status());
    }

    @Test
    void wrongCodesLockTheChallengeAfterFiveAttempts() {
        MockHttpSession session = new MockHttpSession();
        service.issue(session, hospitalAuthentication());

        for (int attempt = 0; attempt < 4; attempt++) {
            OtpChallengeService.VerificationResult result = service.verify(session, "999999");
            assertEquals(OtpChallengeService.Status.INVALID, result.status());
            assertEquals(4 - attempt, result.attemptsRemaining());
        }
        assertEquals(OtpChallengeService.Status.LOCKED, service.verify(session, "999999").status());
        assertFalse(service.hasActiveChallenge(session));
    }

    @Test
    void resendHasCooldownAndAThreeCodeLimit() {
        MockHttpSession session = new MockHttpSession();
        service.issue(session, hospitalAuthentication());
        assertEquals(OtpChallengeService.ResendStatus.COOLDOWN, service.resend(session).status());

        String resendAfterKey = OtpChallengeService.class.getName() + ".resendAfter";
        for (int resend = 0; resend < 3; resend++) {
            session.setAttribute(resendAfterKey, 0L);
            assertEquals(OtpChallengeService.ResendStatus.SENT, service.resend(session).status());
        }
        assertEquals(OtpChallengeService.ResendStatus.LIMIT_REACHED, service.resend(session).status());
    }

    @Test
    void expiredChallengeCannotBeVerified() {
        MockHttpSession session = new MockHttpSession();
        service.issue(session, hospitalAuthentication());
        session.setAttribute(OtpChallengeService.class.getName() + ".expiresAt", 0L);
        assertEquals(OtpChallengeService.Status.EXPIRED, service.verify(session, CODE).status());
    }

    @Test
    void emailDeliveryDoesNotAdvertiseConsoleOtpMode() {
        OtpChallengeService emailService = new OtpChallengeService(
                passwordEncoder, generator, delivery, true, true, "default");
        assertFalse(emailService.isDevelopmentConsoleEnabled());
    }

    private UsernamePasswordAuthenticationToken hospitalAuthentication() {
        return UsernamePasswordAuthenticationToken.authenticated("admin", null,
                List.of(new SimpleGrantedAuthority("ROLE_HOSPITAL")));
    }

    private static class AuthenticationStubCodeGenerator extends OtpCodeGenerator {
        @Override
        public String generate() {
            return CODE;
        }
    }
}
