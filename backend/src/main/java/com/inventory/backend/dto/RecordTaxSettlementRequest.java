package com.inventory.backend.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Validated request body for recording a tax settlement against the ledger. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RecordTaxSettlementRequest {

    @NotNull(message = "A settlement amount is required.")
    @DecimalMin(value = "0.01", message = "Settlement amount must be greater than zero.")
    private BigDecimal amount;

    @Size(max = 50, message = "Tax type must not exceed 50 characters.")
    private String taxType;

    @Size(max = 120, message = "Reference must not exceed 120 characters.")
    private String reference;

    @Size(max = 50, message = "Payment method must not exceed 50 characters.")
    private String paymentMethod;

    private LocalDate settlementDate;
}
