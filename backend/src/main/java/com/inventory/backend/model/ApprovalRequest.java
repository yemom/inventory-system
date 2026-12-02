package com.inventory.backend.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "approval_requests",
        uniqueConstraints = @UniqueConstraint(name = "uk_approval_req_tenant_entity", columnNames = {"tenant_id", "entity_type", "entity_id"}))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ApprovalRequest extends TenantScopedEntity {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_REJECTED = "REJECTED";
    public static final String STATUS_ESCALATED = "ESCALATED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id")
    private Branch branch;

    @Column(name = "entity_type", nullable = false, length = 60)
    private String entityType;

    @Column(name = "entity_id", nullable = false, length = 100)
    private String entityId;

    @Column(length = 120)
    private String reference;

    @Column(precision = 15, scale = 2)
    private BigDecimal amount;

    @Builder.Default
    @Column(nullable = false, length = 24)
    private String status = STATUS_PENDING;

    @Builder.Default
    @Column(name = "current_level", nullable = false)
    private Integer currentLevel = 1;

    @Builder.Default
    @Column(name = "required_levels", nullable = false)
    private Integer requiredLevels = 1;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "requested_by_id")
    private User requestedBy;

    @Column(name = "requested_by_username", length = 120)
    private String requestedByUsername;

    @CreationTimestamp
    @Column(name = "requested_at", nullable = false, updatable = false)
    private LocalDateTime requestedAt;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resolved_by_id")
    private User resolvedBy;

    @Column(name = "resolved_by_username", length = 120)
    private String resolvedByUsername;

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "delegated_to_id")
    private User delegatedTo;

    @Builder.Default
    @Column(nullable = false)
    private boolean escalated = false;

    @Column(name = "escalation_reason", length = 500)
    private String escalationReason;

    @Column(length = 1000)
    private String notes;

    @Version
    @Builder.Default
    @Column(nullable = false)
    private Integer version = 0;
}
