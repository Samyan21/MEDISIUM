package MEDISIUM;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.ui.ExtendedModelMap;

class RegistrationControllerTests {
    private OtpDelivery delivery;
    private OtpCodeGenerator generator;
    private PasswordEncoder passwordEncoder;
    private RegistrationService registrationService;
    private RegistrationController controller;

    @BeforeEach
    void setUp() {
        ApplicationUserRepository users = mock(ApplicationUserRepository.class);
        delivery = mock(OtpDelivery.class);
        generator = mock(OtpCodeGenerator.class);
        passwordEncoder = mock(PasswordEncoder.class);
        when(generator.generate()).thenReturn("012345");
        when(passwordEncoder.encode(anyString())).thenAnswer(call -> "hash:" + call.getArgument(0));
        when(passwordEncoder.matches("StrongPass1234", "hash:StrongPass1234")).thenReturn(true);
        registrationService = new RegistrationService(
                users, delivery, generator, passwordEncoder, true, false, "dev");
        controller = new RegistrationController(registrationService);
    }

    @Test
    void changedEmailGetsClearConflictThenCanRestartAndReceiveItsOwnCode() {
        MockHttpSession session = new MockHttpSession();
        MockHttpServletRequest request = requestWith(session);

        assertEquals("redirect:/register/verify-otp?accountType=patient",
                submit("demo@example.test", request));
        assertEquals("redirect:/register?accountType=patient&error=activeChallenge",
                submit("personal@example.test", request));
        verify(delivery).deliver("demo@example.test", "012345");

        request.setParameter("error", "activeChallenge");
        ExtendedModelMap model = new ExtendedModelMap();
        assertEquals("register", controller.registrationPage(request, "patient", model));
        assertEquals(Boolean.TRUE, model.getAttribute("restartRegistration"));
        assertTrue(((String) model.getAttribute("errorMessage")).contains("different account"));

        assertEquals("redirect:/register?accountType=patient", controller.restartRegistration(request, "patient"));
        assertEquals("redirect:/register/verify-otp?accountType=patient",
                submit("personal@example.test", request));
        verify(delivery).deliver("personal@example.test", "012345");
    }

    @Test
    void verificationUrlCannotSwitchTheAccountTypeBoundToTheSession() {
        MockHttpSession session = new MockHttpSession();
        MockHttpServletRequest request = requestWith(session);
        submit("patient@example.test", request);

        assertEquals("redirect:/register?accountType=hospital&error=activeChallenge",
                controller.verifyOtpPage(request, "hospital", new ExtendedModelMap()));
    }

    private String submit(String email, MockHttpServletRequest request) {
        return controller.requestRegistrationOtp("patient", email, "Test Patient",
                "StrongPass1234", "StrongPass1234", null, null, null, null,
                null, null, null, null, null, request);
    }

    private MockHttpServletRequest requestWith(MockHttpSession session) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setSession(session);
        return request;
    }
}
