package com.inventory.backend.dto;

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
            String contactName, String companyName, String email, String phone,
            String source, BigDecimal expectedValue, Long assignedToId,
            Long customerId, String notes) {}

    public record OpportunityRequest(
            String title, Long leadId, Long customerId, Long ownerId, String stage,
            BigDecimal amount, BigDecimal probability, BigDecimal commissionRate,
            LocalDate expectedCloseDate, String notes) {}

    public record QuoteLineRequest(Long productId, Integer quantity, BigDecimal unitPrice) {}

    public record QuotationRequest(
            Long opportunityId, Long customerId, LocalDate validUntil,
            BigDecimal discount, BigDecimal tax, List<QuoteLineRequest> items) {}

    public record CommissionPayoutRequest(String payoutReference) {}
}
