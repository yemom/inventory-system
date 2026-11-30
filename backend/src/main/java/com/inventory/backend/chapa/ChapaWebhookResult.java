package com.inventory.backend.chapa;

/** Outcome of webhook processing; always acknowledged appropriately. */
public record ChapaWebhookResult(
        boolean accepted,
        boolean duplicate,
        boolean ignored,
        String processingStatus,
        String message
) {

    public static ChapaWebhookResult processed() {
        return new ChapaWebhookResult(true, false, false, "PROCESSED", "ok");
    }

    public static ChapaWebhookResult duplicateEvent() {
        return new ChapaWebhookResult(true, true, false, "DUPLICATE", "already processed");
    }

    public static ChapaWebhookResult ignored(String why) {
        return new ChapaWebhookResult(true, false, true, "PROCESSED", why);
    }

    /**
     * Event was received but could not be safely handled. It is acknowledged to
     * stop infinite Chapa retries, but is reported as ERROR - never as PROCESSED.
     */
    public static ChapaWebhookResult failed(String why) {
        return new ChapaWebhookResult(true, false, false, "ERROR", why);
    }
}
