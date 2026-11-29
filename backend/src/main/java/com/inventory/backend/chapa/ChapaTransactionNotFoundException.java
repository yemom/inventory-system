package com.inventory.backend.chapa;

/** No locally stored transaction exists for the given reference. */
public class ChapaTransactionNotFoundException extends ChapaException {

    public ChapaTransactionNotFoundException(String message) {
        super(message);
    }
}
