package com.inventory.backend.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

/** Validated request body for saving a bank reconciliation. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReconcileBankRequest {

    /** ISO date ({@code 2026-12-01}); defaults to today when omitted. */
    @Size(max = 40, message = "Statement date must not exceed 40 characters.")
    private String statementDate;

    @NotNull(message = "The statement ending balance is required.")
    private BigDecimal statementEndingBalance;

    private List<Long> clearedTransactionIds;

    @Size(max = 1000, message = "Notes must not exceed 1000 characters.")
    private String notes;
}
