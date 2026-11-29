package com.inventory.backend.chapa;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Chapa webhook payload (transaction or payout). NOTHING here is trusted for
 * settlement: only {@code tx_ref} is used to locate the local transaction,
 * and the transaction is re-verified against Chapa's official verification
 * API. Unknown fields are ignored. See
 * https://developer.chapa.co/integrations/webhooks.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ChapaWebhookPayload(
        @JsonProperty("event") String event,
        @JsonProperty("type") String type,                       // transaction type, or "Payout"
        @JsonProperty("first_name") String firstName,
        @JsonProperty("last_name") String lastName,
        @JsonProperty("email") String email,
        @JsonProperty("mobile") String mobile,
        @JsonProperty("currency") String currency,
        @JsonProperty("amount") String amount,
        @JsonProperty("charge") String charge,
        @JsonProperty("status") String status,
        @JsonProperty("mode") String mode,
        @JsonProperty("reference") String reference,             // Chapa-side reference
        @JsonProperty("chapa_reference") String chapaReference,  // payout events
        @JsonProperty("tx_ref") String txRef,                   // our server-generated reference
        @JsonProperty("payment_method") String paymentMethod,
        @JsonProperty("created_at") String createdAt,
        @JsonProperty("updated_at") String updatedAt
) {

    /** Payout/transfer webhooks are NOT incoming customer payments. */
    public boolean isPayout() {
        return "Payout".equalsIgnoreCase(type == null ? "" : type.trim())
                || (event != null && event.startsWith("payout"));
    }
}
