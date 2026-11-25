package MEDISIUM.api;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Controller to handle incoming webhooks from n8n workflows.
 */
@RestController
@RequestMapping("/api/webhook")
public class WebhookController {

    private static final Logger logger = LoggerFactory.getLogger(WebhookController.class);

    /**
     * Endpoint to receive webhook payloads.
     * @param payload the JSON payload sent by n8n
     * @return acknowledgment
     */
    @PostMapping("/receive")
    public ResponseEntity<String> receiveWebhook(@RequestBody Map<String, Object> payload) {
        logger.info("Received webhook payload: {}", payload);
        // Process payload as needed (e.g., trigger internal services)
        // For now, just log and acknowledge.
        return ResponseEntity.ok("Webhook received");
    }
}