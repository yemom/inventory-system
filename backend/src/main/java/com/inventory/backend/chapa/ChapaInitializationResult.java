package com.inventory.backend.chapa;

import java.time.LocalDateTime;

/**
 * Result of a successful Chapa initialization. The local transaction remains
 * PENDING; no payment has been recorded. The caller redirects the browser to
 * {@code checkoutUrl}.
 */
public record ChapaInitializationResult(
        String txRef,
        String checkoutUrl,
        String saleOrderId,
        String status,
        String amount,
        String currency,
        boolean duplicate,
        LocalDateTime reservationExpiresAt
) {
    public ChapaInitializationResult(
            String txRef,
            String checkoutUrl,
            String saleOrderId,
            String status,
            String amount,
            String currency,
            boolean duplicate) {
        this(txRef, checkoutUrl, saleOrderId, status, amount, currency, duplicate, null);
    }
}
