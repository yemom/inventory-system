package com.inventory.backend.chapa;

/**
 * Chapa rejected the request (4xx) or returned an invalid response. Carries a
 * sanitized provider message only; never a secret or raw credential.
 */
public class ChapaApiException extends ChapaException {

    private final int httpStatus;
    private final String providerCode;

    public ChapaApiException(String message, int httpStatus, String providerCode) {
        super(message);
        this.httpStatus = httpStatus;
        this.providerCode = providerCode;
    }

    public ChapaApiException(String message, Throwable cause) {
        super(message, cause);
        this.httpStatus = -1;
        this.providerCode = null;
    }

    public int getHttpStatus() {
        return httpStatus;
    }

    public String getProviderCode() {
        return providerCode;
    }
}
