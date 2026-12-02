package com.inventory.backend.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "approval_policies",
        uniqueConstraints = @UniqueConstraint(name = "uk_approval_policy_tenant_entity", columnNames = {"tenant_id", "entity_type"}))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ApprovalPolicy extends TenantScopedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "entity_type", nullable = false, length = 60)
    private String entityType;

    @Column(name = "required_permission", nullable = false, length = 80)
    private String requiredPermission;

    @Builder.Default
    @Column(name = "threshold_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal thresholdAmount = BigDecimal.ZERO;

    @Builder.Default
    @Column(name = "required_levels", nullable = false)
    private Integer requiredLevels = 1;

    @Builder.Default
    @Column(name = "maker_checker_enforced", nullable = false)
    private boolean makerCheckerEnforced = true;

    @Builder.Default
    @Column(nullable = false)
    private boolean active = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
