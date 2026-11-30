package com.inventory.backend.chapa;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Chapa webhook endpoint. Publicly reachable (Chapa has no JWT) but protected
 * by the documented HMAC-SHA256 signature verification; only this exact
 * endpoint is exempted from JWT auth. Authentication is NOT globally disabled.
 *
 * <p>Raw request body is preserved for signature verification. Documented
 * headers {@code chapa-signature} and {@code x-chapa-signature}; if either
 * matches, the request proceeds. Everything in the payload is re-verified
 * server-side. Respond 200 to acknowledge; non-200 makes Chapa retry.
 */
@RestController
@RequestMapping("/api/v1/payments/chapa")
public class ChapaWebhookController {

    private static final Logger log = LoggerFactory.getLogger(ChapaWebhookController.class);

    private final ChapaPaymentService chapaPaymentService;
    private final ChapaWebhookSignatureVerifier signatureVerifier;
    private final ObjectMapper objectMapper;

    public ChapaWebhookController(ChapaPaymentService chapaPaymentService,
                                  ChapaWebhookSignatureVerifier signatureVerifier,
                                  ObjectMapper objectMapper) {
        this.chapaPaymentService = chapaPaymentService;
        this.signatureVerifier = signatureVerifier;
        this.objectMapper = objectMapper;
    }

    @PostMapping("/webhook")
    public ResponseEntity<Map<String, Object>> webhook(
            @RequestBody(required = false) String rawBody,
            @RequestHeader(value = ChapaWebhookSignatureVerifier.CHAPA_SIGNATURE_HEADER, required = false)
            String chapaSignature,
            @RequestHeader(value = ChapaWebhookSignatureVerifier.X_CHAPA_SIGNATURE_HEADER, required = false)
            String xChapaSignature) {

        String body = rawBody == null ? "" : rawBody;

        // 1. authenticity: exact documented mechanism, constant-time compare
        try {
            signatureVerifier.verify(body, chapaSignature, xChapaSignature);
        } catch (ChapaWebhookSecurityException e) {
            // Reject invalid signatures. No detail leaked.
            return ResponseEntity.status(401).body(Map.of("status", "rejected"));
        }

        // 2. parse (unknown fields ignored); malformed JSON rejected
        ChapaWebhookPayload payload;
        try {
            payload = body.isBlank() ? null : objectMapper.readValue(body, ChapaWebhookPayload.class);
        } catch (Exception e) {
            log.warn("chapa.webhook rejected: unparseable body");
            return ResponseEntity.badRequest().body(Map.of("status", "rejected"));
        }

        String eventKey = ChapaPaymentService.webhookEventKey(payload);

        // 3. process idempotently; payouts ignored; server-side re-verification
        try {
            ChapaWebhookResult result = chapaPaymentService.processWebhook(payload, eventKey);
            // 200 acknowledges receipt (stops retries) but the body must not
            // claim success when the event could not be safely handled.
            return ResponseEntity.ok(Map.of(
                    "status", "ERROR".equals(result.processingStatus()) ? "error" : "ok",
                    "duplicate", result.duplicate(),
                    "processing", result.processingStatus()));
        } catch (ChapaVerificationUnavailableException e) {
            // Chapa verification temporarily down: allow Chapa to retry later.
            return ResponseEntity.status(503).body(Map.of("status", "retry"));
        } catch (ChapaException e) {
            // Don't leak internals; acknowledge-safe. Transaction stays safe.
            log.warn("chapa.webhook processing issue event={}", eventKey);
            return ResponseEntity.ok(Map.of("status", "ok"));
        }
    }
}
