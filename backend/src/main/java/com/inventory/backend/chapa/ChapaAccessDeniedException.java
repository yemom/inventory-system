package com.inventory.backend.chapa;

/** Tenant/branch/sale-ownership check failed. */
public class ChapaAccessDeniedException extends ChapaException {

    public ChapaAccessDeniedException(String message) {
        super(message);
    }
}
