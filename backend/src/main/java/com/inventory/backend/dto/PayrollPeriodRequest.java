package com.inventory.backend.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Validated request body for creating a draft payroll period. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PayrollPeriodRequest {

    // No upper bound: the service accepts any positive year and tests use
    // far-future years to isolate periods from each other.
    @NotNull(message = "A year is required.")
    @Positive(message = "Year must be positive.")
    private Integer year;

    @NotNull(message = "A month is required.")
    @Min(value = 1, message = "Month must be 1-12.")
    @Max(value = 12, message = "Month must be 1-12.")
    private Integer month;
}
