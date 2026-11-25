package MEDISIUM;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;

class RegistrationServiceTests {
    private ApplicationUserRepository users;
    private OtpDelivery delivery;
    private OtpCodeGenerator generator;
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        users = mock(ApplicationUserRepository.class);
        delivery = mock(OtpDelivery.class);
        generator = mock(OtpCodeGenerator.class);
        passwordEncoder = mock(PasswordEncoder.class);
        when(generator.generate()).thenReturn("012345");
        when(passwordEncoder.encode(anyString())).thenAnswer(call -> "hash:" + call.getArgument(0));
    }

    @Test
    void emailRegistrationSendsOtpToTheUnregisteredAddress() {
        RegistrationService service = new RegistrationService(
                users, delivery, generator, passwordEncoder, false, true, "test");
        String email = "new-patient@medisium.test";

        service.requestRegistrationOtp(new MockHttpSession(), "patient", email, "Test Patient",
                "StrongPass1234", "StrongPass1234");

        verify(delivery).deliverToEmailAddress(email, "012345");
        verify(delivery, never()).deliver(anyString(), anyString());
        verifyNoInteractions(users);
    }

    @Test
    void emailRegistrationRejectsMobileNumbersWithoutTryingAnSmsChannel() {
        RegistrationService service = new RegistrationService(
                users, delivery, generator, passwordEncoder, false, true, "test");

        assertThrows(IllegalArgumentException.class,
                () -> service.requestRegistrationOtp(new MockHttpSession(), "patient", "+15551234567", "Test Patient",
                        "StrongPass1234", "StrongPass1234"));

        verifyNoInteractions(delivery, users);
    }

    @Test
    void invalidPasswordIsRejectedBeforeOtpIsSent() {
        RegistrationService service = new RegistrationService(
                users, delivery, generator, passwordEncoder, false, true, "test");

        assertThrows(RegistrationService.InvalidPasswordException.class,
                () -> service.requestRegistrationOtp(new MockHttpSession(), "patient", "new-patient@medisium.test",
                        "Test Patient", "weak", "weak"));

        verifyNoInteractions(delivery, users);
    }

    @Test
    void registrationVerifiesOtpWithoutRequestingPasswordAgainAndPersistsOnlyItsHash() {
        RegistrationService service = new RegistrationService(
                users, delivery, generator, passwordEncoder, false, true, "test");
        when(users.findByEmailIgnoreCase("new-patient@medisium.test")).thenReturn(Optional.empty());
        when(users.findByUsernameIgnoreCase("new-patient@medisium.test")).thenReturn(Optional.empty());
        when(passwordEncoder.matches("012345", "hash:012345")).thenReturn(true);
        MockHttpSession session = new MockHttpSession();

        service.requestRegistrationOtp(session, "patient", "new-patient@medisium.test", "Test Patient",
                "StrongPass1234", "StrongPass1234");
        RegistrationService.VerificationResult verification = service.verifyRegistration(session, "012345");

        assertEquals(RegistrationService.Status.SUCCESS, verification.status());
        assertEquals(RegistrationService.Completion.SUCCESS,
                service.completeRegistration(session, "patient"));
        org.mockito.ArgumentCaptor<ApplicationUser> saved = org.mockito.ArgumentCaptor.forClass(ApplicationUser.class);
        verify(users).save(saved.capture());
        assertEquals("hash:StrongPass1234", saved.getValue().getPassword());
        assertEquals(RegistrationService.Completion.EXPIRED, service.completeRegistration(session, "patient"));
        verify(users, times(1)).save(saved.getValue());
    }

    @Test
    void aDifferentEmailCannotSilentlyReuseAnExistingSessionOtp() {
        RegistrationService service = new RegistrationService(
                users, delivery, generator, passwordEncoder, true, false, "dev");
        MockHttpSession session = new MockHttpSession();
        when(passwordEncoder.matches("StrongPass1234", "hash:StrongPass1234")).thenReturn(true);
        when(passwordEncoder.matches("012345", "hash:012345")).thenReturn(true);

        assertEquals(RegistrationService.RequestStatus.SENT,
                service.requestRegistrationOtp(session, "patient", "demo@example.test", "Demo Patient",
                        "StrongPass1234", "StrongPass1234"));
        assertEquals(RegistrationService.RequestStatus.ACTIVE_CHALLENGE_MISMATCH,
                service.requestRegistrationOtp(session, "patient", "personal@example.test", "Demo Patient",
                        "StrongPass1234", "StrongPass1234"));

        verify(delivery).deliver("demo@example.test", "012345");
        verify(delivery, never()).deliver("personal@example.test", "012345");
        verify(generator, times(1)).generate();
        assertEquals("d***@example.test", service.activeIdentifierHint(session));
        assertEquals(RegistrationService.Status.SUCCESS, service.verifyRegistration(session, "012345").status());
    }

    @Test
    void resubmittingTheSameRegistrationReusesTheExistingCode() {
        RegistrationService service = new RegistrationService(
                users, delivery, generator, passwordEncoder, true, false, "dev");
        MockHttpSession session = new MockHttpSession();
        when(passwordEncoder.matches("StrongPass1234", "hash:StrongPass1234")).thenReturn(true);

        service.requestRegistrationOtp(session, "patient", "USER@example.test", "Test Patient",
                "StrongPass1234", "StrongPass1234");
        assertEquals(RegistrationService.RequestStatus.ALREADY_ACTIVE,
                service.requestRegistrationOtp(session, "patient", "user@example.test", "Test Patient",
                        "StrongPass1234", "StrongPass1234"));

        verify(delivery).deliver("user@example.test", "012345");
        verify(generator, times(1)).generate();
    }

    @Test
    void resendHonorsCooldownAndInvalidatesThePreviousCode() {
        RegistrationService service = new RegistrationService(
                users, delivery, generator, passwordEncoder, true, false, "dev");
        when(generator.generate()).thenReturn("012345", "654321");
        when(passwordEncoder.matches("654321", "hash:654321")).thenReturn(true);
        MockHttpSession session = new MockHttpSession();
        service.requestRegistrationOtp(session, "patient", "new@example.test", "Test Patient",
                "StrongPass1234", "StrongPass1234");

        assertEquals(RegistrationService.ResendStatus.COOLDOWN, service.resendRegistrationOtp(session).status());
        session.setAttribute(RegistrationService.class.getName() + ".resendAfter", 0L);
        assertEquals(RegistrationService.ResendStatus.SENT, service.resendRegistrationOtp(session).status());
        assertEquals(RegistrationService.Status.INVALID, service.verifyRegistration(session, "012345").status());
        assertEquals(RegistrationService.Status.SUCCESS, service.verifyRegistration(session, "654321").status());
        verify(delivery).deliver("new@example.test", "012345");
        verify(delivery).deliver("new@example.test", "654321");
    }

    @Test
    void registrationOtpExpiresAndLocksAfterFiveIncorrectAttempts() {
        RegistrationService service = new RegistrationService(
                users, delivery, generator, passwordEncoder, true, false, "dev");
        MockHttpSession expired = new MockHttpSession();
        service.requestRegistrationOtp(expired, "patient", "expired@example.test", "Test Patient",
                "StrongPass1234", "StrongPass1234");
        expired.setAttribute(RegistrationService.class.getName() + ".expires", 0L);
        assertEquals(RegistrationService.Status.EXPIRED, service.verifyRegistration(expired, "012345").status());
        assertFalse(service.hasActiveRegistrationChallenge(expired));

        MockHttpSession locked = new MockHttpSession();
        service.requestRegistrationOtp(locked, "patient", "locked@example.test", "Test Patient",
                "StrongPass1234", "StrongPass1234");
        for (int attempt = 0; attempt < 4; attempt++) {
            assertEquals(RegistrationService.Status.INVALID, service.verifyRegistration(locked, "999999").status());
        }
        assertEquals(RegistrationService.Status.LOCKED, service.verifyRegistration(locked, "999999").status());
        assertFalse(service.hasActiveRegistrationChallenge(locked));
    }

    @Test
    void deliveryFailureClearsTheChallengeInsteadOfReturningSuccess() {
        RegistrationService service = new RegistrationService(
                users, delivery, generator, passwordEncoder, true, false, "dev");
        org.mockito.Mockito.doThrow(new IllegalStateException("delivery unavailable"))
                .when(delivery).deliver("new@example.test", "012345");
        MockHttpSession session = new MockHttpSession();

        assertThrows(IllegalStateException.class, () -> service.requestRegistrationOtp(session, "patient",
                "new@example.test", "Test Patient", "StrongPass1234", "StrongPass1234"));
        assertFalse(service.hasActiveRegistrationChallenge(session));
    }

    @Test
    void resendIsCappedAtThreeAndCodesAreIsolatedBySession() {
        RegistrationService service = new RegistrationService(
                users, delivery, generator, passwordEncoder, true, false, "dev");
        when(generator.generate()).thenReturn("012345", "111111", "222222", "333333", "444444");
        MockHttpSession first = new MockHttpSession();
        MockHttpSession second = new MockHttpSession();
        service.requestRegistrationOtp(first, "patient", "first@example.test", "First Patient",
                "StrongPass1234", "StrongPass1234");
        service.requestRegistrationOtp(second, "patient", "second@example.test", "Second Patient",
                "StrongPass1234", "StrongPass1234");
        assertEquals(RegistrationService.Status.EXPIRED, service.verifyRegistration(null, "012345").status());
        for (int resend = 0; resend < 3; resend++) {
            first.setAttribute(RegistrationService.class.getName() + ".resendAfter", 0L);
            assertEquals(RegistrationService.ResendStatus.SENT, service.resendRegistrationOtp(first).status());
        }
        first.setAttribute(RegistrationService.class.getName() + ".resendAfter", 0L);
        assertEquals(RegistrationService.ResendStatus.LIMIT_REACHED, service.resendRegistrationOtp(first).status());
        assertEquals("s***@example.test", service.activeIdentifierHint(second));
        assertEquals(RegistrationService.Status.INVALID, service.verifyRegistration(second, "333333").status());
    }
}
