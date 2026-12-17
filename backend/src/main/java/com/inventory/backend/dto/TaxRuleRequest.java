package com.inventory.backend.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Validated tax-rule request. Deliberately excludes {@code verificationStatus}:
 * a rule may only become VERIFIED through the accountant verification endpoint,
 * never by the client posting it back.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TaxRuleRequest {

    /** When present, updates the existing rule instead of creating a new one. */
    private Long id;

    @NotBlank(message = "A tax rule code is required.")
    @Size(max = 80, message = "Code must not exceed 80 characters.")
    private String code;

    @NotBlank(message = "A tax rule name is required.")
    @Size(max = 120, message = "Name must not exceed 120 characters.")
    private String name;

    @NotBlank(message = "A tax rule type is required.")
    @Size(max = 50, message = "Type must not exceed 50 characters.")
    private String type;

    @NotNull(message = "A tax rate is required.")
    @DecimalMin(value = "0.0", message = "Tax rate must be between 0 and 1.")
    @DecimalMax(value = "1.0", message = "Tax rate must be between 0 and 1.")
    private BigDecimal rate;

    @NotNull(message = "An effective-from date is required.")
    private LocalDate effectiveFrom;

    private LocalDate effectiveTo;

    @Size(max = 1000, message = "Source URL must not exceed 1000 characters.")
    private String sourceUrl;

    @Size(max = 4000, message = "Notes must not exceed 4000 characters.")
    private String notes;

    private Boolean active;
}
