package com.inventory.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class CrmDTO {
    private CrmDTO() {}

    public record Lead(
            Long id, String leadNumber, String contactName, String companyName,
            String email, String phone, String source, String status,
            BigDecimal expectedValue, Long assignedToId, String assignedTo,
            Long customerId, String customerName, String notes, LocalDateTime createdAt) {}

    public record Opportunity(
            Long id, String opportunityNumber, String title, Long leadId,
            Long customerId, String customerName, Long ownerId, String ownerName,
            String stage, BigDecimal amount, BigDecimal probability,
            BigDecimal commissionRate, LocalDate expectedCloseDate,
            String notes, LocalDateTime createdAt) {}

    public record QuotationItem(
            Long id, Long productId, String productName, String sku,
            int quantity, BigDecimal unitPrice, BigDecimal lineTotal) {}

    public record Quotation(
            Long id, String quoteNumber, Long opportunityId, String opportunityTitle,
            Long customerId, String customerName, String status, LocalDate validUntil,
            BigDecimal subtotal, BigDecimal discount, BigDecimal tax, BigDecimal total,
            Long saleOrderId, String saleOrderNumber, List<QuotationItem> items,
            LocalDateTime createdAt) {}

    public record Commission(
            Long id, Long opportunityId, String opportunityTitle, Long saleOrderId,
            String saleOrderNumber, Long ownerId, String ownerName, BigDecimal rate,
            BigDecimal saleAmount, BigDecimal commissionAmount, String status,
            String payoutReference, LocalDateTime paidAt, LocalDateTime createdAt) {}

    public record LeadRequest(
            @NotBlank(message = "A contact name is required.")
            @Size(max = 120, message = "Contact name must not exceed 120 characters.")
            String contactName,
            @Size(max = 120, message = "Company name must not exceed 120 characters.")
            String companyName,
            @Email(message = "Email must be a valid address.")
            @Size(max = 120, message = "Email must not exceed 120 characters.")
            String email,
            @Size(max = 40, message = "Phone must not exceed 40 characters.")
            String phone,
            @Size(max = 40, message = "Source must not exceed 40 characters.")
            String source,
            @DecimalMin(value = "0.0", message = "Expected value must not be negative.")
            BigDecimal expectedValue,
            Long assignedToId,
            Long customerId,
            @Size(max = 1000, message = "Notes must not exceed 1000 characters.")
            String notes) {}

    public record OpportunityRequest(
            @NotBlank(message = "A title is required.")
            @Size(max = 120, message = "Title must not exceed 120 characters.")
            String title,
            Long leadId, Long customerId, Long ownerId,
            @Size(max = 40, message = "Stage must not exceed 40 characters.")
            String stage,
            @DecimalMin(value = "0.0", message = "Amount must not be negative.")
            BigDecimal amount,
            @DecimalMin(value = "0.0", message = "Probability must be 0-100.")
            @DecimalMax(value = "100.0", message = "Probability must be 0-100.")
            BigDecimal probability,
            @DecimalMin(value = "0.0", message = "Commission rate must be 0-100.")
            @DecimalMax(value = "100.0", message = "Commission rate must be 0-100.")
            BigDecimal commissionRate,
            LocalDate expectedCloseDate,
            @Size(max = 1000, message = "Notes must not exceed 1000 characters.")
            String notes) {}

    public record QuoteLineRequest(
            @NotNull(message = "A product id is required on each quotation line.")
            Long productId,
            @NotNull(message = "A quantity is required on each quotation line.")
            @Min(value = 1, message = "Quotation line quantity must be at least 1.")
            Integer quantity,
            @NotNull(message = "A unit price is required on each quotation line.")
            @DecimalMin(value = "0.0", message = "Unit price must not be negative.")
            BigDecimal unitPrice) {}

    public record QuotationRequest(
            Long opportunityId, Long customerId, LocalDate validUntil,
            @DecimalMin(value = "0.0", message = "Discount must not be negative.")
            BigDecimal discount,
            @DecimalMin(value = "0.0", message = "Tax must not be negative.")
            BigDecimal tax,
            @NotEmpty(message = "A quotation needs at least one line.")
            @Valid
            List<QuoteLineRequest> items) {}

    public record CommissionPayoutRequest(
            @NotBlank(message = "A payout reference is required.")
            @Size(max = 120, message = "Payout reference must not exceed 120 characters.")
            String payoutReference) {}
}
