package MEDISIUM;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.hamcrest.Matchers.containsString;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.mail.autoconfigure.MailSenderAutoConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ActiveProfiles("test")
@EnableAutoConfiguration(exclude = MailSenderAutoConfiguration.class)
@TestPropertySource(properties = {
    "medisium.bootstrap.enabled=true",
    "medisium.demo.hospital.password=AdminSecurePass123",
    "medisium.demo.admin.email=admin@test.local",
    "medisium.demo.patient.password=PatientPass123",
    "medisium.demo.patient.email=patient@test.local"
})
class PersistentUserAccessTests {
    @Autowired private MockMvc mockMvc;
    @Autowired private ApplicationUserRepository users;
    @Autowired private ApplicationUserDetailsService userDetailsService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private UserAccountService accountService;

    @Test
    void accountServiceEnforcesTheFullPasswordLengthBoundaryAndStoresOnlyHashes() {
        String maxAllowedPassword = "A1" + "a".repeat(126);
        accountService.create(new UserAccountService.CreateUser(
                "boundary.user", null, maxAllowedPassword, UserRole.PATIENT));

        ApplicationUser saved = users.findByUsernameIgnoreCase("boundary.user").orElseThrow();
        assertTrue(passwordEncoder.matches(maxAllowedPassword, saved.getPassword()));
        assertNotEquals(maxAllowedPassword, saved.getPassword());

        String tooLongPassword = "A1" + "a".repeat(127);
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> accountService.create(new UserAccountService.CreateUser(
                        "overlong.user", null, tooLongPassword, UserRole.PATIENT)));
        assertEquals(400, error.getStatusCode().value());
        assertTrue(error.getReason().contains("12-128 characters"));
    }

    @Test
    void usersPersistWithHashedPasswordsAndAdminCanManageAccounts() throws Exception {
        ApplicationUser seededAdmin = (ApplicationUser) userDetailsService.loadUserByUsername("admin");
        assertTrue(passwordEncoder.matches("AdminSecurePass123", seededAdmin.getPassword()));
        assertNotEquals("AdminSecurePass123", seededAdmin.getPassword());

        mockMvc.perform(get("/admin/users").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Account access")));
        mockMvc.perform(get("/api/admin/users").with(user("doctor").roles("DOCTOR")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/doctor/home").with(user("doctor").roles("DOCTOR")))
                .andExpect(status().isOk());
        // Doctor can access clinical management pages
        mockMvc.perform(get("/medical-records").with(user("doctor").roles("DOCTOR")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/appointments").with(user("doctor").roles("DOCTOR")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/patient/home").with(user("patient").roles("PATIENT")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/patients").with(user("patient").roles("PATIENT")))
                .andExpect(status().isForbidden());
        // Doctor cannot access billing (admin/receptionist/hospital only)
        mockMvc.perform(get("/billing").with(user("doctor").roles("DOCTOR")))
                .andExpect(status().isForbidden());
        // Receptionist can access clinical management pages
        mockMvc.perform(get("/medical-records").with(user("reception").roles("RECEPTIONIST")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/appointments").with(user("reception").roles("RECEPTIONIST")))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/admin/users").with(user("admin").roles("ADMIN")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"username":"test.doctor","email":"doctor@example.invalid","password":"DemoDoctorPass123","role":"DOCTOR"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("test.doctor"))
                .andExpect(jsonPath("$.role").value("doctor"))
                .andExpect(jsonPath("$.password").doesNotExist());

        ApplicationUser created = users.findByUsernameIgnoreCase("test.doctor").orElseThrow();
        assertTrue(passwordEncoder.matches("DemoDoctorPass123", created.getPassword()));
        assertNotEquals("DemoDoctorPass123", created.getPassword());

        mockMvc.perform(put("/api/admin/users/{id}", created.getId())
                        .with(user("admin").roles("ADMIN")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"email":"updated-doctor@example.invalid","password":"NewDoctorPassword123","role":"DOCTOR"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("updated-doctor@example.invalid"));
        created = users.findByUsernameIgnoreCase("test.doctor").orElseThrow();
        assertTrue(passwordEncoder.matches("NewDoctorPassword123", created.getPassword()));

        long adminId = users.findByUsernameIgnoreCase("admin").orElseThrow().getId();
        mockMvc.perform(put("/api/admin/users/{id}", adminId)
                        .with(user("admin").roles("ADMIN")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"email":"admin@example.invalid","role":"PATIENT"}
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/admin/users").with(user("admin").roles("ADMIN")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"username":"TEST.DOCTOR","email":"duplicate@example.invalid","password":"DemoDoctorPass123","role":"DOCTOR"}
                                """))
                .andExpect(status().isConflict());

        mockMvc.perform(patch("/api/admin/users/{id}/enabled", created.getId())
                        .with(user("admin").roles("ADMIN")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(false));
        assertTrue(!users.findById(created.getId()).orElseThrow().isEnabled());
    }
}
