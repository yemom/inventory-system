package com.inventory.backend.chapa;

/**
 * Base class for all Chapa integration failures. Nothing in the message ever
 * contains a secret key, webhook secret or sensitive card data.
 */
public class ChapaException extends RuntimeException {

    public ChapaException(String message) {
        super(message);
    }

    public ChapaException(String message, Throwable cause) {
        super(message, cause);
    }
}
