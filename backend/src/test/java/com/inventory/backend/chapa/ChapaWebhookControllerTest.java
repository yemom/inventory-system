package com.inventory.backend.chapa;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Webhook controller must not report an unsafe event as successfully processed. */
class ChapaWebhookControllerTest {

    @Test
    @SuppressWarnings("unchecked")
    void failedProcessing_acknowledgedButReportedAsError() {
        ChapaPaymentService service = mock(ChapaPaymentService.class);
        ChapaWebhookSignatureVerifier verifier = mock(ChapaWebhookSignatureVerifier.class);
        ChapaWebhookController controller = new ChapaWebhookController(service, verifier, new ObjectMapper());

        when(service.processWebhook(any(), any())).thenReturn(ChapaWebhookResult.failed("unsafe"));

        ResponseEntity<Map<String, Object>> response = controller.webhook(
                "{\"event\":\"charge.success\",\"tx_ref\":\"SF-x\"}", "sig", null);

        assertEquals(200, response.getStatusCode().value(), "receipt acknowledged to stop retries");
        assertEquals("error", response.getBody().get("status"));
        assertEquals("ERROR", response.getBody().get("processing"));
        assertNotEquals("ok", response.getBody().get("status"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void successfulProcessing_reportedAsOk() {
        ChapaPaymentService service = mock(ChapaPaymentService.class);
        ChapaWebhookSignatureVerifier verifier = mock(ChapaWebhookSignatureVerifier.class);
        ChapaWebhookController controller = new ChapaWebhookController(service, verifier, new ObjectMapper());

        when(service.processWebhook(any(), any())).thenReturn(ChapaWebhookResult.processed());

        ResponseEntity<Map<String, Object>> response = controller.webhook(
                "{\"event\":\"charge.success\",\"tx_ref\":\"SF-x\"}", "sig", null);

        assertEquals(200, response.getStatusCode().value());
        assertEquals("ok", response.getBody().get("status"));
        assertEquals("PROCESSED", response.getBody().get("processing"));
    }
}
