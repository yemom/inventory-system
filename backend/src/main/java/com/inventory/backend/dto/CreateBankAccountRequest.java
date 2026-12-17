package com.inventory.backend.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/** Validated request body for creating a bank or cash account. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateBankAccountRequest {

    @NotBlank(message = "An account name is required.")
    @Size(max = 120, message = "Account name must not exceed 120 characters.")
    private String accountName;

    @Size(max = 60, message = "Account number must not exceed 60 characters.")
    private String accountNumber;

    @Size(max = 120, message = "Bank name must not exceed 120 characters.")
    private String bankName;

    @Size(max = 40, message = "Account type must not exceed 40 characters.")
    private String accountType;

    @Size(max = 40, message = "GL account code must not exceed 40 characters.")
    private String glAccountCode;

    @DecimalMin(value = "0.00", message = "Opening balance must not be negative.")
    private BigDecimal openingBalance;
}
