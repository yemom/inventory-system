package com.inventory.backend.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/** Validated request body for issuing an AR or AP credit note. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IssueCreditNoteRequest {

    @Pattern(regexp = "CUSTOMER|SUPPLIER", message = "noteType must be CUSTOMER or SUPPLIER.")
    private String noteType;

    private Long customerId;

    private Long supplierId;

    private Long saleOrderId;

    private Long purchaseOrderId;

    @NotNull(message = "A credit note amount is required.")
    @DecimalMin(value = "0.01", message = "Credit note amount must be greater than zero.")
    private BigDecimal amount;

    @Size(max = 500, message = "Reason must not exceed 500 characters.")
    private String reason;
}
