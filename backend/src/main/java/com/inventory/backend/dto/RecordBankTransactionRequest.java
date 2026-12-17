package com.inventory.backend.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/** Validated request body for recording a bank transaction against an account. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RecordBankTransactionRequest {

    /** ISO date ({@code 2026-12-01}); defaults to today when omitted. */
    @Size(max = 40, message = "Transaction date must not exceed 40 characters.")
    private String transactionDate;

    @NotBlank(message = "A transaction type is required.")
    @Size(max = 40, message = "Transaction type must not exceed 40 characters.")
    private String transactionType;

    @NotNull(message = "A transaction amount is required.")
    @DecimalMin(value = "0.01", message = "Transaction amount must be greater than zero.")
    private BigDecimal amount;

    @Size(max = 40, message = "Offset account code must not exceed 40 characters.")
    private String offsetAccountCode;

    private Long counterpartyAccountId;

    @Size(max = 120, message = "Reference must not exceed 120 characters.")
    private String reference;

    @Size(max = 500, message = "Description must not exceed 500 characters.")
    private String description;
}
