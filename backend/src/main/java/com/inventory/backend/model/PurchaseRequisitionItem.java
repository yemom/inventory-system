package com.inventory.backend.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

@Entity
@Table(name = "purchase_requisition_items")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class PurchaseRequisitionItem extends TenantScopedEntity {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "requisition_id", nullable = false)
    private PurchaseRequisition requisition;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Column(nullable = false)
    private Integer quantity;

    @Builder.Default
    @Column(name = "estimated_unit_cost", nullable = false, precision = 15, scale = 2)
    private BigDecimal estimatedUnitCost = BigDecimal.ZERO;

    @Column(length = 500)
    private String notes;
}
