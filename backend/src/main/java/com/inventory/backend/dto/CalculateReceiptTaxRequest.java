package com.inventory.backend.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/** Validated request body for a receipt tax preview (no persistence). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CalculateReceiptTaxRequest {

    @NotNull(message = "An amount is required.")
    @DecimalMin(value = "0.00", message = "Amount must not be negative.")
    private BigDecimal amount;

    @Size(max = 50, message = "Treatment must not exceed 50 characters.")
    private String treatment;

    private Boolean taxInclusive;

    @Size(max = 120, message = "Receipt name must not exceed 120 characters.")
    private String receiptName;
}
