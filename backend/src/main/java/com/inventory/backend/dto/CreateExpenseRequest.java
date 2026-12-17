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

/**
 * Validated request body for recording an operating expense.
 *
 * <p>An expense is always created PENDING; approval is a separate,
 * attributed action under {@code EXPENSE_APPROVE}.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateExpenseRequest {

    @NotNull(message = "An expense amount is required.")
    @DecimalMin(value = "0.01", message = "Expense amount must be greater than zero.")
    private BigDecimal amount;

    @NotBlank(message = "An expense category is required.")
    @Size(max = 100, message = "Category must not exceed 100 characters.")
    private String category;

    @Size(max = 500, message = "Description must not exceed 500 characters.")
    private String description;

    /**
     * The date the cost belongs to; may differ from the day it was entered.
     * Accepts an ISO date ({@code 2026-12-01}) or ISO date-time
     * ({@code 2026-12-01T09:30:00}); parsed by the controller so the
     * date-only form the UI sends stays valid.
     */
    @Size(max = 40, message = "Transaction date must not exceed 40 characters.")
    private String transactionDate;

    @Size(max = 1000, message = "Notes must not exceed 1000 characters.")
    private String notes;
}
