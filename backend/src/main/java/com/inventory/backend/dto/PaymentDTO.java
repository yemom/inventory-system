package com.inventory.backend.dto;

import com.inventory.backend.model.Payment;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class PaymentDTO {
    private Long id;
    private String reference;
    private String orderReference;
    private String type;
    private String direction;
    private String partyType;
    private String party;
    private String customerName;
    private String supplierName;
    private String paymentMethod;
    private BigDecimal amount;
    private String status;
    private LocalDateTime transactionDate;
    private LocalDateTime createdAt;
    private String externalReference;
    private String notes;
    private String createdBy;

    public static PaymentDTO from(Payment payment) {
        PaymentDTO dto = new PaymentDTO();
        dto.setId(payment.getId());
        dto.setReference(payment.getReference());
        dto.setOrderReference(payment.getOrderReference());
        dto.setType(payment.getEffectiveDirection());
        dto.setDirection(payment.getEffectiveDirection());
        dto.setPartyType(payment.getPartyType());
        dto.setCustomerName(payment.getCustomer() == null ? null : payment.getCustomer().getName());
        dto.setSupplierName(payment.getSupplier() == null ? null : payment.getSupplier().getCompanyName());
        dto.setParty(dto.getCustomerName() != null ? dto.getCustomerName()
                : dto.getSupplierName() != null ? dto.getSupplierName() : payment.getOrderReference());
        dto.setPaymentMethod(payment.getPaymentMethod());
        dto.setAmount(payment.getAmount());
        dto.setStatus(payment.getStatus());
        dto.setTransactionDate(payment.getEffectiveTransactionDate());
        dto.setCreatedAt(payment.getCreatedAt());
        dto.setExternalReference(payment.getExternalReference());
        dto.setNotes(payment.getNotes());
        dto.setCreatedBy(payment.getCreatedBy());
        return dto;
    }
}
