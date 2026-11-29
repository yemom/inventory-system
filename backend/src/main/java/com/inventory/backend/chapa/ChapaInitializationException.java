package com.inventory.backend.chapa;

/**
 * Chapa could not initialize a transaction (network failure, rejection, or
 * invalid response). No payment is credited and the local record is not left
 * looking completed; callers may start a NEW initialization with a fresh
 * transaction reference.
 */
public class ChapaInitializationException extends ChapaException {

    public ChapaInitializationException(String message, Throwable cause) {
        super(message, cause);
    }

    public ChapaInitializationException(String message) {
        super(message);
    }
}
