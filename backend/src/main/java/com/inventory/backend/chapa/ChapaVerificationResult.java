package com.inventory.backend.chapa;

import java.math.BigDecimal;

/**
 * Outcome of server-side verification. {@code verified} is true only when
 * Chapa's official verification API confirmed reference, amount, currency and
 * success status AND exactly one payment was recorded. Non-verified results
 * never affect collected money, sale balances or accounting.
 */
public record ChapaVerificationResult(
        String txRef,
        ChapaTransaction.Status status,
        boolean verified,
        boolean alreadyProcessed,
        BigDecimal amount,
        String currency,
        Long paymentId,
        Long saleOrderId,
        BigDecimal saleAmountPaid,
        BigDecimal saleOutstanding,
        String salePaymentStatus,
        String message,
        boolean reconciliationRequired,
        String reconciliationNote
) {

    public ChapaVerificationResult(
            String txRef,
            ChapaTransaction.Status status,
            boolean verified,
            boolean alreadyProcessed,
            BigDecimal amount,
            String currency,
            Long paymentId,
            Long saleOrderId,
            BigDecimal saleAmountPaid,
            BigDecimal saleOutstanding,
            String salePaymentStatus,
            String message) {
        this(txRef, status, verified, alreadyProcessed, amount, currency, paymentId,
                saleOrderId, saleAmountPaid, saleOutstanding, salePaymentStatus, message,
                false, null);
    }

    public static ChapaVerificationResult of(ChapaTransaction tx, boolean verified, boolean alreadyProcessed,
                                             String message, BigDecimal saleAmountPaid, BigDecimal saleOutstanding,
                                             String salePaymentStatus) {
        return new ChapaVerificationResult(tx.getTxRef(), tx.getStatus(), verified, alreadyProcessed,
                tx.getAmount(), tx.getCurrency(), tx.getPaymentId(), tx.getSaleOrderId(),
                saleAmountPaid, saleOutstanding, salePaymentStatus, message,
                tx.isReconciliationRequired(), tx.getReconciliationNote());
    }
}
