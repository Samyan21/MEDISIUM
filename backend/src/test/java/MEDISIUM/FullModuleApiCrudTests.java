package MEDISIUM;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ActiveProfiles("test")
class FullModuleApiCrudTests {
    @Autowired private MockMvc mockMvc;
    @MockitoBean private N8nWebhookService n8nWebhookService;

    @Test
    void relatedHospitalModulesSupportCrudAndPreserveReferentialSafety() throws Exception {
        long departmentId = create("/api/departments", """
                {"name":"Demo Cardiology","description":"Test department","location":"Block Z","contactNumber":"9000000000","status":"Active"}
                """);
        mockMvc.perform(get("/api/departments/{id}", departmentId).with(user("admin").roles("HOSPITAL")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Demo Cardiology"));
        mockMvc.perform(put("/api/departments/{id}", departmentId).with(user("admin").roles("HOSPITAL"))
                        .with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                                {"name":"Demo Cardiology","description":"Updated test department","location":"Block Y","contactNumber":"9000000001","status":"Active"}
                                """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.location").value("Block Y"));

        long patientId = create("/api/patients", """
                {"name":"MediSium API Test Patient","age":34,"gender":"Female","phone":"9000000011","email":"crud-test@example.invalid","address":"Test address","bloodGroup":"O+"}
                """);
        mockMvc.perform(get("/api/patients/{id}", patientId).with(user("admin").roles("HOSPITAL")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("MediSium API Test Patient"));
        mockMvc.perform(put("/api/patients/{id}", patientId).with(user("admin").roles("HOSPITAL"))
                        .with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                                {"name":"MediSium API Test Patient Updated","age":35,"gender":"Female","phone":"9000000012","email":"crud-test@example.invalid","address":"Updated test address","bloodGroup":"O+"}
                                """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.age").value(35));

        long doctorId = create("/api/doctors", """
                {"name":"Dr API Test","specialization":"Cardiology","phone":"9000000021","email":"doctor-test@example.invalid","department":"Demo Cardiology","availableDays":"Mon,Tue,Wed,Thu,Fri,Sat,Sun","consultationDuration":30,"status":"Available"}
                """);
        mockMvc.perform(get("/api/doctors/{id}", doctorId).with(user("admin").roles("HOSPITAL")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.specialization").value("Cardiology"));
        mockMvc.perform(put("/api/doctors/{id}", doctorId).with(user("admin").roles("HOSPITAL"))
                        .with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                                {"name":"Dr API Test","specialization":"Cardiology and Internal Medicine","phone":"9000000022","email":"doctor-test@example.invalid","department":"Demo Cardiology","availableDays":"Mon,Tue,Wed,Thu,Fri,Sat,Sun","consultationDuration":30,"status":"Available"}
                                """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.phone").value("9000000022"));

        String appointmentDate = LocalDate.now().plusDays(7).toString();
        long appointmentId = create("/api/appointments", """
                {"patientId":%d,"doctorId":%d,"appointmentDate":"%s","appointmentTime":"09:00","reason":"API workflow check","status":"Scheduled","priority":"Normal"}
                """.formatted(patientId, doctorId, appointmentDate));
        verify(n8nWebhookService).sendAppointmentCreatedEventAfterCommit(eq(appointmentId), eq(patientId),
                eq(doctorId), eq(appointmentDate), eq("09:00"), eq("API workflow check"),
                eq("MediSium API Test Patient Updated"), eq("crud-test@example.invalid"), eq("Dr API Test"),
                eq("Cardiology and Internal Medicine"));
        mockMvc.perform(get("/api/appointments/{id}", appointmentId).with(user("admin").roles("HOSPITAL")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("Scheduled"));
        mockMvc.perform(put("/api/appointments/{id}", appointmentId).with(user("admin").roles("HOSPITAL"))
                        .with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                                {"patientId":%d,"doctorId":%d,"appointmentDate":"%s","appointmentTime":"09:00","reason":"Updated API workflow check","status":"Scheduled","priority":"Urgent"}
                                """.formatted(patientId, doctorId, appointmentDate)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.priority").value("Urgent"));

        long recordId = create("/api/medical-records", """
                {"patientId":%d,"doctorId":%d,"appointmentId":%d,"diagnosis":"Demo diagnosis","symptoms":"Demo symptoms","treatment":"Rest","notes":"API test"}
                """.formatted(patientId, doctorId, appointmentId));
        mockMvc.perform(get("/api/medical-records/{id}", recordId).with(user("admin").roles("HOSPITAL")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.diagnosis").value("Demo diagnosis"));
        mockMvc.perform(put("/api/medical-records/{id}", recordId).with(user("admin").roles("HOSPITAL"))
                        .with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                                {"patientId":%d,"doctorId":%d,"appointmentId":%d,"diagnosis":"Updated demo diagnosis","symptoms":"Demo symptoms","treatment":"Rest","notes":"API test"}
                                """.formatted(patientId, doctorId, appointmentId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.diagnosis").value("Updated demo diagnosis"));

        long prescriptionId = create("/api/prescriptions", """
                {"patientId":%d,"doctorId":%d,"appointmentId":%d,"medicineName":"Demo medicine","dosage":"10 mg","frequency":"Daily","duration":"5 days","instructions":"After meals"}
                """.formatted(patientId, doctorId, appointmentId));
        mockMvc.perform(get("/api/prescriptions/{id}", prescriptionId).with(user("admin").roles("HOSPITAL")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.medicineName").value("Demo medicine"));
        mockMvc.perform(put("/api/prescriptions/{id}", prescriptionId).with(user("admin").roles("HOSPITAL"))
                        .with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                                {"patientId":%d,"doctorId":%d,"appointmentId":%d,"medicineName":"Updated demo medicine","dosage":"10 mg","frequency":"Daily","duration":"5 days","instructions":"After meals"}
                                """.formatted(patientId, doctorId, appointmentId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.medicineName").value("Updated demo medicine"));

        long billId = create("/api/billing", """
                {"patientId":%d,"appointmentId":%d,"consultationFee":80.10,"medicineCharges":0.20,"otherCharges":0.30,"totalAmount":99999.99,"paymentStatus":"Pending","paymentMethod":"Cash"}
                """.formatted(patientId, appointmentId));
        mockMvc.perform(get("/api/billing/{id}", billId).with(user("admin").roles("HOSPITAL")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalAmount").value(80.60));
        mockMvc.perform(put("/api/billing/{id}", billId).with(user("admin").roles("HOSPITAL"))
                        .with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                                {"patientId":%d,"appointmentId":%d,"consultationFee":100.00,"medicineCharges":0,"otherCharges":0,"totalAmount":0,"paymentStatus":"Paid","paymentMethod":"Card"}
                                """.formatted(patientId, appointmentId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalAmount").value(100.00));

        mockMvc.perform(delete("/api/patients/{id}", patientId).with(user("admin").roles("HOSPITAL")).with(csrf()))
                .andExpect(status().isConflict());
        mockMvc.perform(delete("/api/doctors/{id}", doctorId).with(user("admin").roles("HOSPITAL")).with(csrf()))
                .andExpect(status().isConflict());
        deleteOk("/api/billing/" + billId);
        deleteOk("/api/prescriptions/" + prescriptionId);
        deleteOk("/api/medical-records/" + recordId);
        deleteOk("/api/appointments/" + appointmentId);
        deleteOk("/api/doctors/" + doctorId);
        deleteOk("/api/patients/" + patientId);
        deleteOk("/api/departments/" + departmentId);
    }

    @Test
    void appointmentRejectsInvalidReferencesAndPastDates() throws Exception {
        mockMvc.perform(post("/api/appointments").with(user("admin").roles("HOSPITAL")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"patientId":99999999,"doctorId":99999999,"appointmentDate":"2000-01-01","appointmentTime":"09:00","reason":"invalid","status":"Scheduled","priority":"Normal"}
                                """))
                .andExpect(status().isBadRequest());
    }

    private long create(String path, String json) throws Exception {
        MvcResult result = mockMvc.perform(post(path).with(user("admin").roles("HOSPITAL")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isCreated()).andReturn();
        return Long.parseLong(result.getResponse().getHeader("Location").replaceAll(".*/", ""));
    }

    private void deleteOk(String path) throws Exception {
        mockMvc.perform(delete(path).with(user("admin").roles("HOSPITAL")).with(csrf()))
                .andExpect(status().isNoContent());
    }
}
