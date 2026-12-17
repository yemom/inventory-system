package com.inventory.backend.exception;

import com.inventory.backend.chapa.ChapaApiException;
import com.inventory.backend.chapa.ChapaInitializationException;
import com.inventory.backend.filter.RequestIdFilter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GlobalExceptionHandlerChapaTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @AfterEach
    void clearRequestId() {
        MDC.clear();
    }

    @Test
    void providerValidationRejectionIsNotMisreportedAsBadGateway() {
        MDC.put(RequestIdFilter.MDC_REQUEST_ID_KEY, "req-provider-400");
        var response = handler.handleChapaInitialization(new ChapaInitializationException(
                "provider rejected", new ChapaApiException("sanitized", 400, "HTTP_400"), false, "SF-ref"));

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, response.getStatusCode());
        assertEquals("CHAPA_INITIALIZATION_REJECTED", response.getBody().getCode());
        assertEquals("req-provider-400", response.getBody().getRequestId());
        assertFalse(response.getBody().getMessage().contains("No payment was recorded"));
    }

    @Test
    void ambiguousProviderOutcomeReturnsReconciliationReferenceAndRequestId() {
        MDC.put(RequestIdFilter.MDC_REQUEST_ID_KEY, "req-ambiguous-500");
        var response = handler.handleChapaInitialization(new ChapaInitializationException(
                "timeout", null, true, "SF-reconcile-1"));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatusCode());
        assertEquals("CHAPA_RECONCILIATION_REQUIRED", response.getBody().getCode());
        assertEquals("req-ambiguous-500", response.getBody().getRequestId());
        assertEquals("SF-reconcile-1", response.getBody().getTransactionReference());
        assertTrue(response.getBody().getMessage().contains("Do not start another payment"));
    }
}
