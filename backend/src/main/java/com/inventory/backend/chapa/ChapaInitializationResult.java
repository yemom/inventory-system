package com.inventory.backend.chapa;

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
        boolean duplicate
) {
}
