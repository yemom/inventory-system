package com.inventory.backend.chapa;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** Response of Chapa's documented GET /v1/refund/{ref_id}/verify. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ChapaRefundVerificationResponse(
        @JsonProperty("message") String message,
        @JsonProperty("status") String status,
        @JsonProperty("data") Data data
) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Data(
            @JsonProperty("amount") String amount,
            @JsonProperty("currency") String currency,
            @JsonProperty("ref_id") String refId,
            @JsonProperty("payment_reference") String paymentReference,
            @JsonProperty("merchant_reference") String merchantReference,
            @JsonProperty("status") String status,
            @JsonProperty("created_at") String createdAt,
            @JsonProperty("updated_at") String updatedAt
    ) {
    }

    public boolean apiSucceeded() {
        return "success".equalsIgnoreCase(status == null ? "" : status.trim()) && data != null;
    }
}
