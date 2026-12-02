package com.inventory.backend.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

@Entity
@Table(name = "cycle_count_lines")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CycleCountLine extends TenantScopedEntity {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cycle_count_id", nullable = false)
    private CycleCount cycleCount;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "location_id")
    private WarehouseLocation location;

    @Column(name = "expected_qty", nullable = false)
    private int expectedQty;

    @Column(name = "counted_qty", nullable = false)
    private int countedQty;

    @Column(name = "variance_qty", nullable = false)
    private int varianceQty;

    @Builder.Default
    @Column(name = "unit_cost", nullable = false, precision = 15, scale = 4)
    private BigDecimal unitCost = BigDecimal.ZERO;

    @Builder.Default
    @Column(name = "variance_value", nullable = false, precision = 15, scale = 2)
    private BigDecimal varianceValue = BigDecimal.ZERO;
}
