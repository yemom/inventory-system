package com.inventory.backend.chapa;

/**
 * Chapa could not initialize a transaction. No payment is credited and the
 * local record is not left looking completed.
 *
 * <p>{@link #isAmbiguous()} distinguishes:
 * <ul>
 *   <li><b>explicit rejection / non-ambiguous</b> ({@code ambiguous=false}):
 *       Chapa explicitly rejected, or responded that no transaction exists, or
 *       the local reservation failed — safe to release the reservation and
 *       start a NEW attempt with a fresh reference/key;</li>
 *   <li><b>ambiguous</b> ({@code ambiguous=true}): network timeout, dropped
 *       connection, 5xx, or unreadable response — the provider <b>may</b> have
 *       created the transaction even though StockFlow got no usable response.
 *       The reservation is NOT released and NOT marked failed; nothing is
 *       auto-retried; reconcile via Chapa's verification API
 *       ({@code reconcileAmbiguousInitialization}) before any new attempt.</li>
 * </ul>
 */
public class ChapaInitializationException extends ChapaException {

    private final boolean ambiguous;
    private final String transactionReference;

    public ChapaInitializationException(String message, Throwable cause) {
        super(message, cause);
        this.ambiguous = true; // default conservative
        this.transactionReference = null;
    }

    public ChapaInitializationException(String message, Throwable cause, boolean ambiguous) {
        super(message, cause);
        this.ambiguous = ambiguous;
        this.transactionReference = null;
    }

    public ChapaInitializationException(String message, Throwable cause, boolean ambiguous,
                                        String transactionReference) {
        super(message, cause);
        this.ambiguous = ambiguous;
        this.transactionReference = transactionReference;
    }

    public ChapaInitializationException(String message) {
        super(message);
        this.ambiguous = true;
        this.transactionReference = null;
    }

    public ChapaInitializationException(String message, boolean ambiguous) {
        super(message);
        this.ambiguous = ambiguous;
        this.transactionReference = null;
    }

    public boolean isAmbiguous() {
        return ambiguous;
    }

    public String getTransactionReference() {
        return transactionReference;
    }
}
