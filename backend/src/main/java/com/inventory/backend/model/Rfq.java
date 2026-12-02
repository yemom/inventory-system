package com.inventory.backend.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "rfqs", uniqueConstraints = {
        @UniqueConstraint(name = "uk_rfqs_tenant_number", columnNames = {"tenant_id", "rfq_number"})
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Rfq extends TenantScopedEntity {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id")
    private Branch branch;

    @Column(name = "rfq_number", nullable = false, length = 80)
    private String rfqNumber;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "requisition_id")
    private PurchaseRequisition requisition;

    @Column(nullable = false, length = 255)
    private String title;

    @Builder.Default
    @Column(nullable = false, length = 30)
    private String status = "OPEN";

    @Column(name = "closing_date")
    private LocalDate closingDate;

    @Column(name = "awarded_quotation_id")
    private Long awardedQuotationId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "purchase_order_id")
    private PurchaseOrder purchaseOrder;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_id")
    private User createdBy;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
