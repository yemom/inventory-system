package com.inventory.backend.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/** Validated request body for creating or updating an approval policy. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpsertApprovalPolicyRequest {

    @Size(max = 100, message = "Permission must not exceed 100 characters.")
    private String requiredPermission;

    @DecimalMin(value = "0.00", message = "Threshold amount must not be negative.")
    private BigDecimal thresholdAmount;

    @Min(value = 1, message = "Required levels must be at least 1.")
    private Integer requiredLevels;

    private Boolean makerCheckerEnforced;

    private Boolean active;
}
