package com.inventory.backend.chapa;

/** A webhook failed authenticity verification and must be rejected. */
public class ChapaWebhookSecurityException extends ChapaException {

    public ChapaWebhookSecurityException(String message) {
        super(message);
    }

    public ChapaWebhookSecurityException(String message, Throwable cause) {
        super(message, cause);
    }
}
