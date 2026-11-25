package MEDISIUM;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.hamcrest.Matchers.containsString;

import org.springframework.test.context.ActiveProfiles;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ActiveProfiles("test")
class AmbulanceApiTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void requesterCanSubmitGpsAndFollowDispatchedAmbulance() throws Exception {
        MvcResult createResult = mockMvc.perform(post("/api/ambulances/requests")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "latitude": 19.0760,
                                  "longitude": 72.8777,
                                  "accuracyMeters": 18.0,
                                  "contactPhone": "9000000000",
                                  "emergencyType": "Medical emergency"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("REQUESTED"))
                .andExpect(jsonPath("$.trackingToken").isNotEmpty())
                .andReturn();

        Matcher tokenMatch = Pattern.compile("\"trackingToken\"\\s*:\\s*\"([^\"]+)\"")
                .matcher(createResult.getResponse().getContentAsString());
        assertTrue(tokenMatch.find(), "creation response should include a private tracking token");
        String trackingToken = tokenMatch.group(1);
        long requestId = Long.parseLong(createResult.getResponse().getHeader("Location")
                .replaceAll(".*/", ""));

        mockMvc.perform(get("/api/ambulances/requests")
                        .with(user("admin").roles("HOSPITAL")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(requestId));

        mockMvc.perform(patch("/api/ambulances/requests/{id}/dispatch", requestId)
                        .with(user("admin").roles("HOSPITAL"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"ambulanceCode":"MED-TEST","etaMinutes":12}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISPATCHED"));

        mockMvc.perform(put("/api/ambulances/requests/{id}/location", requestId)
                        .with(user("admin").roles("HOSPITAL"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"latitude":19.0800,"longitude":72.8800}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EN_ROUTE"));

        mockMvc.perform(get("/ambulances/driver/{id}", requestId).with(user("admin").roles("HOSPITAL")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Share live location")));

        mockMvc.perform(get("/api/ambulances/tracking/{token}", trackingToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EN_ROUTE"))
                .andExpect(jsonPath("$.ambulanceCode").value("MED-TEST"))
                .andExpect(jsonPath("$.ambulanceLatitude").value(19.08))
                .andExpect(jsonPath("$.contactPhone").doesNotExist())
                .andExpect(jsonPath("$.contactName").doesNotExist())
                .andExpect(jsonPath("$.notes").doesNotExist())
                .andExpect(jsonPath("$.driverPhone").doesNotExist())
                .andExpect(jsonPath("$.trackingToken").doesNotExist());

        mockMvc.perform(patch("/api/ambulances/requests/{id}/status", requestId)
                        .with(user("admin").roles("HOSPITAL")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ARRIVED\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ARRIVED"));
        mockMvc.perform(patch("/api/ambulances/requests/{id}/status", requestId)
                        .with(user("admin").roles("HOSPITAL")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETED"));
        mockMvc.perform(get("/api/ambulances/tracking/{token}", trackingToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETED"));
    }

    @Test
    void emergencyPagesRenderWithExpectedAccess() throws Exception {
        mockMvc.perform(get("/ambulance/request"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-location-request")))
                .andExpect(content().string(containsString("You do not need to type an address")));
        mockMvc.perform(get("/ambulance/track/demo-token"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/ambulances").with(user("admin").roles("HOSPITAL")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/js/ambulance.js"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("navigator.geolocation.getCurrentPosition")))
                .andExpect(content().string(containsString("navigator.geolocation.watchPosition")))
                .andExpect(content().string(containsString("window.setInterval(update, 5000)")));
        mockMvc.perform(get("/api/ambulances/requests"))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void rejectsInvalidGpsAndLocationUpdatesBeforeDispatch() throws Exception {
        mockMvc.perform(post("/api/ambulances/requests").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"latitude":91.0,"longitude":72.0,"contactPhone":"9000000000"}
                                """))
                .andExpect(status().isBadRequest());

        MvcResult createResult = mockMvc.perform(post("/api/ambulances/requests").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"latitude":19.0760,"longitude":72.8777,"contactPhone":"9000000000","notes":"private location details"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        long requestId = Long.parseLong(createResult.getResponse().getHeader("Location").replaceAll(".*/", ""));
        String trackingToken = Pattern.compile("\"trackingToken\"\\s*:\\s*\"([^\"]+)\"")
                .matcher(createResult.getResponse().getContentAsString()).results()
                .map(match -> match.group(1)).findFirst().orElseThrow();

        mockMvc.perform(put("/api/ambulances/requests/{id}/location", requestId)
                        .with(user("admin").roles("HOSPITAL")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"latitude":19.08,"longitude":72.88}
                                """))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch("/api/ambulances/requests/{id}/status", requestId)
                        .with(user("admin").roles("HOSPITAL")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"ARRIVED"}
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/ambulances/tracking/{token}", trackingToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contactPhone").doesNotExist())
                .andExpect(jsonPath("$.notes").doesNotExist());
    }
}
