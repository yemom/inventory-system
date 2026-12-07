package com.inventory.backend.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "production_orders",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_production_order_tenant_number",
                        columnNames = {"tenant_id", "order_number"}),
                @UniqueConstraint(name = "uk_production_order_idempotency",
                        columnNames = {"tenant_id", "idempotency_key"})
        })
@Getter
@Setter
@NoArgsConstructor
public class ProductionOrder extends TenantScopedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_number", nullable = false, length = 80)
    private String orderNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "bom_id", nullable = false)
    private ManufacturingBom bom;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "warehouse_id", nullable = false)
    private Warehouse warehouse;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id")
    private Branch branch;

    @Column(name = "target_quantity", nullable = false)
    private Integer targetQuantity;

    @Column(name = "completed_quantity", nullable = false)
    private Integer completedQuantity = 0;

    @Column(nullable = false, length = 20)
    private String status = "PLANNED";

    @Column(name = "expected_date")
    private LocalDate expectedDate;

    @Column(name = "total_material_cost", nullable = false, precision = 15, scale = 2)
    private BigDecimal totalMaterialCost = BigDecimal.ZERO;

    @Column(name = "idempotency_key", nullable = false, length = 100)
    private String idempotencyKey;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_id")
    private User createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "completed_by_id")
    private User completedBy;

    @OneToMany(mappedBy = "productionOrder", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ProductionOrderMaterial> materials = new ArrayList<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Version
    private Integer version;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
