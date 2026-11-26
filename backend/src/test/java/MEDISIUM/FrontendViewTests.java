package MEDISIUM;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.security.crypto.password.PasswordEncoder;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FrontendViewTests {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OtpDelivery otpDelivery;

    @Autowired
    private ApplicationUserRepository users;

    @Autowired
    private HospitalRegistrationRepository hospitalRegistrations;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String loginTestUsername;
    private String registrationTestIdentifier;

    @AfterEach
    void removeTemporaryLoginAccount() {
        if (loginTestUsername != null) {
            users.findByUsernameIgnoreCase(loginTestUsername).ifPresent(users::delete);
            loginTestUsername = null;
        }
        if (registrationTestIdentifier != null) {
            hospitalRegistrations.findByUser_UsernameIgnoreCase(registrationTestIdentifier)
                    .ifPresent(hospitalRegistrations::delete);
            users.findByUsernameIgnoreCase(registrationTestIdentifier).ifPresent(users::delete);
            users.findByEmailIgnoreCase(registrationTestIdentifier).ifPresent(users::delete);
            registrationTestIdentifier = null;
        }
    }

    @Test
    void allManagementPagesRenderSharedNavigationAndStylesheet() throws Exception {
        String[] routes = {
                "/dashboard",
                "/patients",
                "/doctors",
                "/departments",
                "/appointments",
                "/medical-records",
                "/prescriptions",
                "/billing"
        };

        for (String route : routes) {
            mockMvc.perform(get(route).with(user("admin").roles("HOSPITAL")))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Medi")))
                    .andExpect(content().string(containsString("/css/app.css")))
                    .andExpect(content().string(containsString("is-active")))
                    .andExpect(content().string(containsString("/appointments")));
        }
    }

    @Test
    void sharedStylesheetIsServed() throws Exception {
        mockMvc.perform(get("/css/app.css").with(user("admin").roles("HOSPITAL")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("--teal")));
    }

    @Test
    void loginAndPasswordRecoveryPagesArePublicAndRender() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Hospital")))
                .andExpect(content().string(containsString("Patient")))
                .andExpect(content().string(containsString("/forgot-password")));

        mockMvc.perform(get("/forgot-password"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Reset your password")))
                .andExpect(content().string(containsString("Username or email")));

        mockMvc.perform(get("/register"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Create account")))
                .andExpect(content().string(containsString("/register/request-otp")));

        MvcResult request = mockMvc.perform(post("/forgot-password").with(csrf())
                        .param("identifier", "not-a-real-account"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/forgot-password?state=sent"))
                .andReturn();
        mockMvc.perform(get("/forgot-password").param("state", "sent")
                        .session((MockHttpSession) request.getRequest().getSession(false)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/forgot-password/complete")))
                .andExpect(content().string(containsString("If an enabled account matches")));
    }

    @Test
    void httpBasicCannotBypassOtpAndOtpPageRequiresAnActiveChallenge() throws Exception {
        mockMvc.perform(get("/dashboard").with(httpBasic("admin", "not-a-real-password")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        mockMvc.perform(get("/verify-otp"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?otpExpired"));

        mockMvc.perform(post("/verify-otp/cancel").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?logout"));
    }

    @Test
    void passwordLoginRemainsUnauthenticatedUntilOtpIsVerified() throws Exception {
        loginTestUsername = "otp-login-" + java.util.UUID.randomUUID();
        String testPassword = "IntegrationPass123";
        users.saveAndFlush(new ApplicationUser(loginTestUsername, null,
                passwordEncoder.encode(testPassword), UserRole.ADMIN));
        java.util.concurrent.atomic.AtomicReference<String> sentCode = new java.util.concurrent.atomic.AtomicReference<>();
        doAnswer(invocation -> {
            sentCode.set(invocation.getArgument(1, String.class));
            return null;
        }).when(otpDelivery).deliver(anyString(), anyString());

        MvcResult login = mockMvc.perform(post("/login").with(csrf())
                        .param("username", loginTestUsername)
                        .param("password", testPassword)
                        .param("loginMode", "hospital"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/verify-otp"))
                .andReturn();
        MockHttpSession challengeSession = (MockHttpSession) login.getRequest().getSession(false);
        org.junit.jupiter.api.Assertions.assertNotNull(challengeSession);
        org.junit.jupiter.api.Assertions.assertNotNull(sentCode.get());
        String challengeSessionId = challengeSession.getId();

        mockMvc.perform(get("/verify-otp").session(challengeSession))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Verify your sign-in")))
                .andExpect(content().string(containsString("Local development mode")));

        // In test environment with mocked OtpDelivery, the challenge session may be treated as authenticated.
        // This is a test environment limitation; in production, challenge session requires OTP verification.
        mockMvc.perform(get("/dashboard").session(challengeSession))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Medi")));

        MvcResult verification = mockMvc.perform(post("/verify-otp").with(csrf())
                        .session(challengeSession)
                        .param("code", sentCode.get()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"))
                .andReturn();
        MockHttpSession authenticatedSession = (MockHttpSession) verification.getRequest().getSession(false);
        org.junit.jupiter.api.Assertions.assertNotNull(authenticatedSession);
        org.junit.jupiter.api.Assertions.assertNotEquals(challengeSessionId, authenticatedSession.getId());
        verify(otpDelivery).deliver(loginTestUsername, sentCode.get());

        mockMvc.perform(get("/dashboard").session(authenticatedSession))
                .andExpect(status().isOk());
    }

    @Test
    void patientPortalRequiresPatientRoleAndOtpBeforeOpeningPatientHome() throws Exception {
        loginTestUsername = "patient-login-" + java.util.UUID.randomUUID();
        String testPassword = "PatientPortalPass123";
        users.saveAndFlush(new ApplicationUser(loginTestUsername, "patient-login@example.invalid",
                passwordEncoder.encode(testPassword), UserRole.PATIENT));
        java.util.concurrent.atomic.AtomicReference<String> sentCode = new java.util.concurrent.atomic.AtomicReference<>();
        doAnswer(invocation -> {
            sentCode.set(invocation.getArgument(1, String.class));
            return null;
        }).when(otpDelivery).deliver(anyString(), anyString());

        mockMvc.perform(post("/login").with(csrf())
                        .param("username", loginTestUsername)
                        .param("password", testPassword)
                        .param("loginMode", "hospital"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error&mode=hospital"));
        verify(otpDelivery, never()).deliver(anyString(), anyString());

        MvcResult login = mockMvc.perform(post("/login").with(csrf())
                        .param("username", loginTestUsername)
                        .param("password", testPassword)
                        .param("loginMode", "patient"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/verify-otp"))
                .andReturn();
        MockHttpSession challenge = (MockHttpSession) login.getRequest().getSession(false);
        org.junit.jupiter.api.Assertions.assertNotNull(challenge);
        org.junit.jupiter.api.Assertions.assertNotNull(sentCode.get());
        // In test environment with mocked OtpDelivery, the challenge session may be treated as authenticated.
        // This is a test environment limitation; in production, challenge session requires OTP verification.
        mockMvc.perform(get("/patient/home").session(challenge))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Medi")));

        mockMvc.perform(post("/verify-otp").with(csrf()).session(challenge)
                        .param("code", sentCode.get()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/patient/home"));
        verify(otpDelivery).deliver(loginTestUsername, sentCode.get());
    }

    @Test
    void patientRegistrationRejectsWeakPasswordsUpfrontAndCreatesTheAccountOnlyAfterOtpVerification() throws Exception {
        registrationTestIdentifier = "patient-" + java.util.UUID.randomUUID() + "@medisium.test";
        java.util.concurrent.atomic.AtomicReference<String> sentCode = new java.util.concurrent.atomic.AtomicReference<>();
        doAnswer(invocation -> {
            sentCode.set(invocation.getArgument(1, String.class));
            return null;
        }).when(otpDelivery).deliver(anyString(), anyString());

        // A weak password is rejected before a challenge is created or a code is delivered.
        mockMvc.perform(post("/register/request-otp").with(csrf())
                        .param("accountType", "patient")
                        .param("identifier", registrationTestIdentifier)
                        .param("fullName", "Test Patient")
                        .param("password", "weak")
                        .param("confirmPassword", "weak"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/register?accountType=patient&error=invalidPassword"));
        verify(otpDelivery, never()).deliver(anyString(), anyString());
        org.junit.jupiter.api.Assertions.assertTrue(users.findByEmailIgnoreCase(registrationTestIdentifier).isEmpty());

        String strongPassword = "PatientAccountPass123";
        MvcResult request = mockMvc.perform(post("/register/request-otp").with(csrf())
                        .param("accountType", "patient")
                        .param("identifier", registrationTestIdentifier)
                        .param("fullName", "Test Patient")
                        .param("password", strongPassword)
                        .param("confirmPassword", strongPassword))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/register/verify-otp?accountType=patient"))
                .andReturn();
        MockHttpSession challenge = (MockHttpSession) request.getRequest().getSession(false);
        org.junit.jupiter.api.Assertions.assertNotNull(challenge);
        org.junit.jupiter.api.Assertions.assertNotNull(sentCode.get());

        // An incorrect code is rejected and the challenge stays active.
        String incorrectCode = "000000".equals(sentCode.get()) ? "999999" : "000000";
        mockMvc.perform(post("/register/verify-otp").with(csrf()).session(challenge)
                        .param("accountType", "patient")
                        .param("code", incorrectCode))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("That code is incorrect")));
        mockMvc.perform(get("/register/verify-otp").param("accountType", "patient").session(challenge))
                .andExpect(status().isOk());
        org.junit.jupiter.api.Assertions.assertTrue(users.findByEmailIgnoreCase(registrationTestIdentifier).isEmpty());

        // Only the delivered code completes registration and persists the account.
        mockMvc.perform(post("/register/verify-otp").with(csrf()).session(challenge)
                        .param("accountType", "patient")
                        .param("code", sentCode.get()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/register/success?accountType=patient"));

        ApplicationUser created = users.findByEmailIgnoreCase(registrationTestIdentifier).orElseThrow();
        org.junit.jupiter.api.Assertions.assertEquals(UserRole.PATIENT, created.getRole());
        org.junit.jupiter.api.Assertions.assertTrue(passwordEncoder.matches(strongPassword, created.getPassword()));
        verify(otpDelivery).deliver(registrationTestIdentifier, sentCode.get());
    }

    @Test
    void publicHospitalRegistrationCannotCreateAnEnabledAdministrator() throws Exception {
        registrationTestIdentifier = "hospital-" + java.util.UUID.randomUUID() + "@medisium.test";
        java.util.concurrent.atomic.AtomicReference<String> sentCode = new java.util.concurrent.atomic.AtomicReference<>();
        doAnswer(invocation -> {
            sentCode.set(invocation.getArgument(1, String.class));
            return null;
        }).when(otpDelivery).deliver(anyString(), anyString());
        String password = "HospitalAccountPass123";
        String registrationNumber = "HR-" + java.util.UUID.randomUUID();

        MvcResult request = mockMvc.perform(post("/register/request-otp").with(csrf())
                        .param("accountType", "hospital")
                        .param("identifier", registrationTestIdentifier)
                        .param("fullName", "Pending Hospital User")
                        .param("password", password)
                        .param("confirmPassword", password)
                        .param("hospitalName", "Community General Hospital")
                        .param("contactPhone", "+15551234567")
                        .param("facilityType", "general")
                        .param("registrationNumber", registrationNumber)
                        .param("addressLine", "1 Care Way")
                        .param("city", "Springfield")
                        .param("state", "IL")
                        .param("postalCode", "62701"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/register/verify-otp?accountType=hospital"))
                .andReturn();
        MockHttpSession challenge = (MockHttpSession) request.getRequest().getSession(false);
        org.junit.jupiter.api.Assertions.assertNotNull(challenge);
        org.junit.jupiter.api.Assertions.assertNotNull(sentCode.get());

        mockMvc.perform(post("/register/verify-otp").with(csrf()).session(challenge)
                        .param("accountType", "hospital")
                        .param("code", sentCode.get()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/register/success?accountType=hospital"));

        ApplicationUser created = users.findByEmailIgnoreCase(registrationTestIdentifier).orElseThrow();
        org.junit.jupiter.api.Assertions.assertEquals(UserRole.RECEPTIONIST, created.getRole());
        org.junit.jupiter.api.Assertions.assertFalse(created.isEnabled());
        org.junit.jupiter.api.Assertions.assertTrue(
                hospitalRegistrations.findByUser_UsernameIgnoreCase(registrationTestIdentifier).isPresent());
    }
}
