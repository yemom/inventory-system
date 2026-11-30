package com.inventory.backend.chapa;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** Response of Chapa's documented refund initiation endpoint. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ChapaRefundResponse(
        @JsonProperty("message") String message,
        @JsonProperty("status") String status,
        @JsonProperty("data") Data data
) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Data(
            @JsonProperty("ref_id") String refId,
            @JsonProperty("reference") String reference,
            @JsonProperty("status") String status
    ) {
    }

    public String refId() {
        return data == null ? null : data.refId();
    }

    public boolean hasRefId() {
        String id = refId();
        return id != null && !id.isBlank();
    }

    /** Chapa uses `status: success` for an accepted request; `ref_id` is mandatory. */
    public boolean accepted() {
        return hasRefId() && (status == null || "success".equalsIgnoreCase(status.trim()));
    }
}
