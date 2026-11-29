package com.inventory.backend.chapa;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Chapa {@code callback_url} target. Chapa sends a server-side GET with
 * {@code trx_ref}, {@code ref_id}, {@code status}. NONE of those are trusted:
 * nothing is recorded from the callback payload; we only trigger server-side
 * verification against Chapa's official verification API. Publicly reachable
 * because Chapa has no JWT, but it can only ever cause a re-check; it can
 * never forge success. Minimal security exception; nothing is revealed.
 */
@RestController
@RequestMapping("/api/v1/payments/chapa")
public class ChapaCallbackController {

    private static final Logger log = LoggerFactory.getLogger(ChapaCallbackController.class);

    private final ChapaPaymentService chapaPaymentService;

    public ChapaCallbackController(ChapaPaymentService chapaPaymentService) {
        this.chapaPaymentService = chapaPaymentService;
    }

    @GetMapping("/callback")
    public ResponseEntity<Void> callback(
            @RequestParam(value = "trx_ref", required = false) String trxRef,
            @RequestParam(value = "ref_id", required = false) String refId,
            @RequestParam(value = "status", required = false) String status) {
        // 'status' query param is deliberately ignored.
        String txRef = trxRef;
        if (txRef == null || txRef.isBlank()) {
            // Some flows echo our tx_ref under a different name; never trust a frontend-supplied one
            txRef = null;
        }
        if (txRef != null && chapaPaymentService.isEnabled()) {
            try {
                chapaPaymentService.verifyAndSettleForSystem(txRef, "system-callback", "callback");
            } catch (ChapaVerificationUnavailableException e) {
                // leave pending; verification API unavailable; safe to retry later
            } catch (ChapaException e) {
                // unknown tx_ref or mismatch; nothing credited
            }
        }
        // Always 200: never leak transaction/customer details back.
        log.info("chapa.callback received (trx_ref present={}, status ignored)", txRef != null);
        return ResponseEntity.ok().build();
    }
}
