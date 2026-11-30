package com.inventory.backend.chapa;

/**
 * Maps Chapa's external transaction status strings onto StockFlow's controlled
 * internal state machine. Chapa is not assumed to send only known values: any
 * unrecognized string maps to {@link ChapaTransaction.Status#UNKNOWN}, which
 * is never credited and always requires a safe retry/manual review.
 *
 * <p>Internal lifecycle:
 * {@code PENDING -> COMPLETED} or {@code PENDING -> FAILED | CANCELLED |
 * EXPIRED}, with {@code UNKNOWN} as a holding state. {@code COMPLETED} is
 * terminal and idempotent: repeated verification of a completed transaction
 * never credits twice.
 */
public final class ChapaStatusMapper {

    private ChapaStatusMapper() {
    }

    /** Chapa-reported transaction status -> internal status. */
    public static ChapaTransaction.Status toInternal(String chapaStatus) {
        if (chapaStatus == null) {
            return ChapaTransaction.Status.UNKNOWN;
        }
        return switch (chapaStatus.trim().toLowerCase()) {
            // Chapa uses "success" for a settled transaction.
            case "success", "successful", "completed" -> ChapaTransaction.Status.COMPLETED;
            case "pending", "processing", "initiated", "queued" -> ChapaTransaction.Status.PENDING;
            case "failed", "failure", "declined" -> ChapaTransaction.Status.FAILED;
            case "cancelled", "canceled", "cancel" -> ChapaTransaction.Status.CANCELLED;
            case "expired", "timeout" -> ChapaTransaction.Status.EXPIRED;
            default -> ChapaTransaction.Status.UNKNOWN;
        };
    }

    /**
     * Whether a transition between internal states is legal. Terminal
     * {@code COMPLETED} can never move again; nothing can skip verification
     * straight into completion.
     */
    public static boolean isLegalTransition(ChapaTransaction.Status from, ChapaTransaction.Status to) {
        if (from == to) {
            return true; // idempotent no-op
        }
        return switch (from) {
            case PENDING, UNKNOWN -> to == ChapaTransaction.Status.COMPLETED
                    || to == ChapaTransaction.Status.FAILED
                    || to == ChapaTransaction.Status.CANCELLED
                    || to == ChapaTransaction.Status.EXPIRED
                    || to == ChapaTransaction.Status.UNKNOWN
                    || to == ChapaTransaction.Status.PENDING;
            case COMPLETED, FAILED, CANCELLED, EXPIRED -> false;
        };
    }
}
