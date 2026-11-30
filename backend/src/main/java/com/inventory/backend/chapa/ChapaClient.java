package com.inventory.backend.chapa;

/**
 * Boundary to Chapa's official HTTP API. StockFlow never simulates Chapa:
 * every initialization and verification is a real call to the configured
 * Chapa environment. Implementations must never log secrets, raw card data
 * or full payloads containing credentials, must apply connection/response
 * timeouts, must not retry initialization, and may safely retry verification.
 */
public interface ChapaClient {

    /**
     * POST {baseUrl}/transaction/initialize with Bearer auth.
     *
     * @throws ChapaApiException if Chapa rejects the request or responds invalidly
     * @throws ChapaInitializationException on network/timeout failure; never retried
     */
    ChapaInitializeResponse initializeTransaction(ChapaInitializeRequest request);

    /**
     * GET {baseUrl}/transaction/verify/{tx_ref} with Bearer auth.
     *
     * <p>Safe retry for transient failures only (timeouts, 5xx), bounded by
     * {@code chapa.verify-max-attempts}; never retries 4xx.
     *
     * @throws ChapaVerificationUnavailableException if verification cannot be completed
     */
    ChapaVerifyResponse verifyTransaction(String txRef);

    /**
     * POST {base}/refund/{chapaReference} - documented Chapa refund initiation.
     * Form body: reason, amount, reference (our unique id), meta[reference].
     */
    ChapaRefundResponse initiateRefund(ChapaRefundRequest request);

    /** GET {base}/refund/{refId}/verify - documented refund status lookup. */
    ChapaRefundVerificationResponse verifyRefund(String refId);
}
