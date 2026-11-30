package com.inventory.backend.chapa;

/** Request/domain validation failure for a Chapa payment. No money moves. */
public class ChapaPaymentException extends ChapaException {

    public ChapaPaymentException(String message) {
        super(message);
    }

    public ChapaPaymentException(String message, Throwable cause) {
        super(message, cause);
    }
}
