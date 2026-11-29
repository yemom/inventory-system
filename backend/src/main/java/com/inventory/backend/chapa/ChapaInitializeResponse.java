package com.inventory.backend.chapa;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Response from Chapa {@code POST /v1/transaction/initialize}.
 *
 * <p>{@code data.checkout_url} is Chapa's hosted checkout page. StockFlow
 * redirects the customer there; it never imitates it. Unknown fields are
 * ignored. {@code status} must be {@code success} for initialization to count.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ChapaInitializeResponse(
        @JsonProperty("message") String message,
        @JsonProperty("status") String status,
        @JsonProperty("data") Data data
) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Data(
            @JsonProperty("checkout_url") String checkoutUrl
    ) {
    }

    /** True only when Chapa reports success AND provides a checkout URL. */
    public boolean isSuccessfulInitialization() {
        return "success".equalsIgnoreCase(status == null ? "" : status.trim())
                && data != null
                && data.checkoutUrl() != null
                && !data.checkoutUrl().isBlank();
    }

    public String checkoutUrl() {
        return data == null ? null : data.checkoutUrl();
    }
}
