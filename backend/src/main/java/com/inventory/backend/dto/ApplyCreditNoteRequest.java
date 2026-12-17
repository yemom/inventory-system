package com.inventory.backend.dto;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Validated request body for applying a credit note to an order. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ApplyCreditNoteRequest {

    @NotNull(message = "A target order id is required.")
    private Long targetOrderId;
}
