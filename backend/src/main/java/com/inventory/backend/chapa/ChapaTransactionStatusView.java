package com.inventory.backend.chapa;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Non-sensitive view of a Chapa transaction. Never exposes secrets. */
public record ChapaTransactionStatusView(
        String txRef,
        ChapaTransaction.Status status,
        Long saleOrderId,
        String saleOrderNumber,
        Long customerId,
        BigDecimal amount,
        String currency,
        boolean checkoutCreated,
        LocalDateTime initializedAt,
        LocalDateTime verifiedAt,
        int verificationAttempts,
        Long paymentId,
        String webhookStatus,
        LocalDateTime settledAt
) {

    public static ChapaTransactionStatusView of(ChapaTransaction tx) {
        return new ChapaTransactionStatusView(
                tx.getTxRef(), tx.getStatus(), tx.getSaleOrderId(), tx.getSaleOrderNumber(),
                tx.getCustomerId(), tx.getAmount(), tx.getCurrency(),
                tx.getCheckoutUrl() != null, tx.getInitializedAt(), tx.getVerifiedAt(),
                tx.getVerificationAttempts(), tx.getPaymentId(), tx.getWebhookStatus(), tx.getSettledAt());
    }
}
