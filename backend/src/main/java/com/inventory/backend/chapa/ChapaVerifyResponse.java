package com.inventory.backend.chapa;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Response from Chapa's documented {@code GET /v1/transaction/verify/{tx_ref}}.
 *
 * <p>Outer {@code status} reflects whether the API call succeeded; the
 * transaction's own state is {@code data.status}. Every field of
 * {@code data} is optional on the wire and re-checked server-side before any
 * money is recorded. Unknown fields are ignored; unknown status strings are
 * mapped to {@code UNKNOWN} by {@link ChapaStatusMapper}, never trusted.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ChapaVerifyResponse(
        @JsonProperty("message") String message,
        @JsonProperty("status") String status,
        @JsonProperty("data") Data data
) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Data(
            @JsonProperty("first_name") String firstName,
            @JsonProperty("last_name") String lastName,
            @JsonProperty("email") String email,
            @JsonProperty("currency") String currency,
            @JsonProperty("amount") String amount,
            @JsonProperty("charge") String charge,
            @JsonProperty("mode") String mode,
            @JsonProperty("method") String method,
            @JsonProperty("type") String type,
            @JsonProperty("status") String status,
            @JsonProperty("reference") String reference,
            @JsonProperty("tx_ref") String txRef,
            @JsonProperty("created_at") String createdAt,
            @JsonProperty("updated_at") String updatedAt
    ) {
    }

    /** True when the API call itself succeeded and data is present. */
    public boolean apiSucceeded() {
        return "success".equalsIgnoreCase(status == null ? "" : status.trim()) && data != null;
    }
}
