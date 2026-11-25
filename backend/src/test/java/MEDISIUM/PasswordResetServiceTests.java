package MEDISIUM;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class PasswordResetServiceTests {
    private static final String CODE = "083417";
    private static final String STRONG_PASSWORD = "MediSium-NewPass21";

    private ApplicationUserRepository users;
    private OtpDelivery delivery;
    private BCryptPasswordEncoder encoder;
    private PasswordResetService service;
    private ApplicationUser account;

    @BeforeEach
    void setUp() {
        users = mock(ApplicationUserRepository.class);
        delivery = mock(OtpDelivery.class);
        encoder = new BCryptPasswordEncoder();
        service = new PasswordResetService(users, delivery, new FixedCodeGenerator(), encoder, true, false, "default");
        account = new ApplicationUser("admin", "admin@example.test", encoder.encode("OldPassword21"), UserRole.ADMIN);
        when(users.findByUsernameIgnoreCase("admin")).thenReturn(Optional.of(account));
        when(users.findByEmailIgnoreCase("admin@example.test")).thenReturn(Optional.of(account));
    }

    @Test
    void sendsHashedSingleUseCodeAndChangesTheStoredPassword() {
        MockHttpSession session = new MockHttpSession();
        service.request(session, "admin");

        verify(delivery).deliver("admin", CODE);
        assertTrue(service.hasActiveChallenge(session));
        for (String name : java.util.Collections.list(session.getAttributeNames())) {
            assertNotEquals(CODE, session.getAttribute(name), "Reset code must not be stored in plaintext");
        }

        assertEquals(PasswordResetService.Completion.INVALID, service.complete(session, "999999", STRONG_PASSWORD));
        assertEquals(PasswordResetService.Completion.SUCCESS, service.complete(session, CODE, STRONG_PASSWORD));
        verify(users).save(account);
        assertTrue(encoder.matches(STRONG_PASSWORD, account.getPassword()));
        assertFalse(service.hasActiveChallenge(session));
        assertEquals(PasswordResetService.Completion.EXPIRED, service.complete(session, CODE, STRONG_PASSWORD));
    }

    @Test
    void acceptsEmailIdentifierAndEnforcesExpiryAndPasswordStrength() {
        MockHttpSession session = new MockHttpSession();
        service.request(session, "admin@example.test");
        verify(delivery).deliver("admin", CODE);
        assertEquals(PasswordResetService.Completion.INVALID_PASSWORD,
                service.complete(session, CODE, "weak"));

        session.setAttribute(PasswordResetService.class.getName() + ".expires", 0L);
        assertEquals(PasswordResetService.Completion.EXPIRED,
                service.complete(session, CODE, STRONG_PASSWORD));
    }

    @Test
    void doesNotCreateChallengesForUnknownAccounts() {
        MockHttpSession session = new MockHttpSession();
        service.request(session, "nobody");
        assertFalse(service.hasActiveChallenge(session));
    }

    private static class FixedCodeGenerator extends OtpCodeGenerator {
        @Override public String generate() { return CODE; }
    }
}
