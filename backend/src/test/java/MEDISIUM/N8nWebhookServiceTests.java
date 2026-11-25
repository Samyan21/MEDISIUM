package MEDISIUM;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.client.RestTemplate;

class N8nWebhookServiceTests {

    @AfterEach
    void clearTransactionSynchronization() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
        TransactionSynchronizationManager.clear();
    }

    @Test
    void appointmentWebhookIsSentOnlyAfterCommitWithMinimalEmailPayload() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        when(restTemplate.postForEntity(anyString(), any(), eq(String.class)))
                .thenReturn(ResponseEntity.ok("accepted"));
        N8nWebhookService service = configuredService(restTemplate);

        TransactionSynchronizationManager.initSynchronization();
        service.sendAppointmentCreatedEventAfterCommit(41L, 7L, 9L, "2026-11-02", "09:30",
                "Routine review", "Test Patient", "patient@example.invalid", "Dr Test",
                "Cardiology");

        verify(restTemplate, never()).postForEntity(anyString(), any(), eq(String.class));
        List<TransactionSynchronization> synchronizations =
                TransactionSynchronizationManager.getSynchronizations();
        synchronizations.forEach(synchronization -> synchronization.afterCommit());

        @SuppressWarnings("unchecked")
        org.mockito.ArgumentCaptor<HttpEntity<Map<String, Object>>> request =
                org.mockito.ArgumentCaptor.forClass(HttpEntity.class);
        verify(restTemplate).postForEntity(eq("https://n8n.example.invalid/webhook/appointment-created"),
                request.capture(), eq(String.class));
        assertEquals("test-only-shared-secret", request.getValue().getHeaders().getFirst("X-Medisium-Signature"));
        assertEquals("patient@example.invalid", request.getValue().getBody().get("patientEmail"));
        assertEquals("MediSium Hospital <noreply@example.invalid>", request.getValue().getBody().get("fromEmail"));
        assertEquals(41L, request.getValue().getBody().get("appointmentId"));
    }

    @Test
    void appointmentWebhookDoesNotSendWhenNoTransactionSynchronizationExists() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        N8nWebhookService service = configuredService(restTemplate);

        service.sendAppointmentCreatedEventAfterCommit(41L, 7L, 9L, "2026-11-02", "09:30",
                "Routine review", "Test Patient", "patient@example.invalid", "Dr Test",
                "Cardiology");

        verify(restTemplate, never()).postForEntity(anyString(), any(), eq(String.class));
        assertFalse(TransactionSynchronizationManager.isSynchronizationActive());
    }

    private N8nWebhookService configuredService(RestTemplate restTemplate) {
        N8nWebhookService service = new N8nWebhookService(restTemplate);
        ReflectionTestUtils.setField(service, "enabled", true);
        ReflectionTestUtils.setField(service, "webhookUrl",
                "https://n8n.example.invalid/webhook/appointment-created");
        ReflectionTestUtils.setField(service, "webhookSecret", "test-only-shared-secret");
        ReflectionTestUtils.setField(service, "senderEmail", "MediSium Hospital <noreply@example.invalid>");
        ReflectionTestUtils.setField(service, "maxRetries", 0);
        return service;
    }
}
