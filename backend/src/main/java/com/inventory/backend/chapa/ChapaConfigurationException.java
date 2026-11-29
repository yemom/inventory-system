package com.inventory.backend.chapa;

/** Chapa is enabled but required configuration is missing or unsafe. */
public class ChapaConfigurationException extends ChapaException {

    public ChapaConfigurationException(String message) {
        super(message);
    }
}
