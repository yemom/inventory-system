package com.inventory.backend.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "manufacturing_bom_items",
        uniqueConstraints = @UniqueConstraint(name = "uk_manufacturing_bom_component",
                columnNames = {"tenant_id", "bom_id", "component_product_id"}))
@Getter
@Setter
@NoArgsConstructor
public class ManufacturingBomItem extends TenantScopedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "bom_id", nullable = false)
    private ManufacturingBom bom;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "component_product_id", nullable = false)
    private Product component;

    @Column(nullable = false)
    private Integer quantity;

    @Column(length = 500)
    private String notes;
}
