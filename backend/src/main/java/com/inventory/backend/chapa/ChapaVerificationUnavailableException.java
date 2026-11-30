package com.inventory.backend.chapa;

/**
 * Chapa's verification endpoint could not be reached or did not answer in
 * time. The local transaction is left in its pending state and a safe retry
 * is permitted; nothing is credited.
 */
public class ChapaVerificationUnavailableException extends ChapaException {

    public ChapaVerificationUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }

    public ChapaVerificationUnavailableException(String message) {
        super(message);
    }
}
