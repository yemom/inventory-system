package com.inventory.backend.chapa;

/** Internal command for Chapa's documented POST /v1/refund/{chapaReference}. */
public record ChapaRefundRequest(
        String chapaReference,   // Chapa-issued reference of the ORIGINAL payment (AP...)
        String amount,           // plain string, 2 decimals
        String reason,
        String reference         // our unique refund request id (idempotency)
) {
}
