package MEDISIUM;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PortalRecordIsolationTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private ApplicationUserRepository users;
    @Autowired private PatientRepository patients;
    @Autowired private DoctorRepository doctors;
    @Autowired private AppointmentRepository appointments;
    @Autowired private MedicalRecordRepository records;
    @Autowired private PrescriptionRepository prescriptions;

    @Test
    void patientAndDoctorPortalsOnlyRenderTheirLinkedRecords() throws Exception {
        Patient patientOne = patients.saveAndFlush(new Patient("Patient One", 32, "Female", "9000000101",
                "patient-one-isolation@example.invalid", "Test address one", "A+"));
        Patient patientTwo = patients.saveAndFlush(new Patient("Patient Two", 38, "Male", "9000000102",
                "patient-two-isolation@example.invalid", "Test address two", "B+"));
        Doctor doctorOne = doctors.saveAndFlush(new Doctor("Doctor One", "Cardiology", "9000000201",
                "doctor-one-isolation@example.invalid", "Cardiology", "Mon,Tue,Wed,Thu,Fri,Sat,Sun", 30,
                "Available"));
        Doctor doctorTwo = doctors.saveAndFlush(new Doctor("Doctor Two", "Neurology", "9000000202",
                "doctor-two-isolation@example.invalid", "Neurology", "Mon,Tue,Wed,Thu,Fri,Sat,Sun", 30,
                "Available"));

        String appointmentDate = LocalDate.now().plusDays(7).toString();
        Appointment appointmentOne = appointments.saveAndFlush(new Appointment(patientOne.getId(), doctorOne.getId(),
                appointmentDate, "09:30", "Patient one visit", "Scheduled", "Normal"));
        Appointment appointmentTwo = appointments.saveAndFlush(new Appointment(patientTwo.getId(), doctorTwo.getId(),
                appointmentDate, "10:00", "Patient two visit", "Scheduled", "Normal"));
        records.saveAllAndFlush(List.of(
                new MedicalRecord(patientOne.getId(), doctorOne.getId(), appointmentOne.getId(),
                        "PATIENT_ONE_DIAGNOSIS", "Patient one symptoms", "Patient one treatment", "Patient one note"),
                new MedicalRecord(patientTwo.getId(), doctorTwo.getId(), appointmentTwo.getId(),
                        "PATIENT_TWO_DIAGNOSIS", "Patient two symptoms", "Patient two treatment", "Patient two note")));
        prescriptions.saveAllAndFlush(List.of(
                new Prescription(patientOne.getId(), doctorOne.getId(), appointmentOne.getId(),
                        "PATIENT_ONE_MEDICINE", "10 mg", "Daily", "5 days", "Patient one instructions"),
                new Prescription(patientTwo.getId(), doctorTwo.getId(), appointmentTwo.getId(),
                        "PATIENT_TWO_MEDICINE", "20 mg", "Daily", "3 days", "Patient two instructions")));
        users.saveAllAndFlush(List.of(
                new ApplicationUser("patient.one.isolation", patientOne.getEmail(), "unused-test-hash", UserRole.PATIENT),
                new ApplicationUser("doctor.one.isolation", doctorOne.getEmail(), "unused-test-hash", UserRole.DOCTOR)));

        mockMvc.perform(get("/patient/home").with(user("patient.one.isolation").roles("PATIENT")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("PATIENT_ONE_DIAGNOSIS")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("PATIENT_ONE_MEDICINE")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("PATIENT_TWO_DIAGNOSIS"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("PATIENT_TWO_MEDICINE"))));

        mockMvc.perform(get("/doctor/home").with(user("doctor.one.isolation").roles("DOCTOR")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("PATIENT_ONE_DIAGNOSIS")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("PATIENT_ONE_MEDICINE")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("PATIENT_TWO_DIAGNOSIS"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("PATIENT_TWO_MEDICINE"))));
    }
}
