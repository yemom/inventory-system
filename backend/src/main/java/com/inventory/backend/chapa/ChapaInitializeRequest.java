package com.inventory.backend.chapa;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Request body for Chapa's documented
 * {@code POST /v1/transaction/initialize} endpoint.
 *
 * <p>Field names follow Chapa's official JSON contract (snake_case). Amount is
 * sent as a plain string with two decimals; currency is ETB for the Ethiopian
 * sandbox flow. {@code tx_ref} is always server-generated and unique.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ChapaInitializeRequest(
        @JsonProperty("amount") String amount,
        @JsonProperty("currency") String currency,
        @JsonProperty("email") String email,
        @JsonProperty("first_name") String firstName,
        @JsonProperty("last_name") String lastName,
        @JsonProperty("phone_number") String phoneNumber,
        @JsonProperty("tx_ref") String txRef,
        @JsonProperty("callback_url") String callbackUrl,
        @JsonProperty("return_url") String returnUrl,
        @JsonProperty("customization") Customization customization
) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Customization(
            @JsonProperty("title") String title,
            @JsonProperty("description") String description
    ) {
    }
}
