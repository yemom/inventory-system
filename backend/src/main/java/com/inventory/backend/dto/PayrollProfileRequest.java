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

/** Validated request body for saving an employee payroll profile. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PayrollProfileRequest {

    @NotNull(message = "A userId is required.")
    private Long userId;

    @NotNull(message = "A basic salary is required.")
    @DecimalMin(value = "0.00", message = "Basic salary must not be negative.")
    private BigDecimal basicSalary;

    @NotNull(message = "An effective-from date is required.")
    private LocalDate effectiveFrom;

    private Boolean pensionEligible;

    @Size(max = 60, message = "Bank account must not exceed 60 characters.")
    private String bankAccountMasked;
}
