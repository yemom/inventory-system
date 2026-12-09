package com.inventory.backend.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RecordPaymentRequest {

    @NotNull(message = "A payment amount is required.")
    @DecimalMin(value = "0.01", message = "Payment amount must be greater than zero.")
    private BigDecimal amount;

    @Size(max = 50, message = "Payment method must not exceed 50 characters.")
    private String method;

    @Size(max = 120, message = "Reference must not exceed 120 characters.")
    private String reference;

    @Size(max = 1000, message = "Notes must not exceed 1000 characters.")
    private String notes;
}
