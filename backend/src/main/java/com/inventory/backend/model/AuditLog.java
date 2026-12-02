package com.inventory.backend.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import java.time.LocalDateTime;

@Entity
@Table(name = "audit_logs")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class AuditLog extends TenantScopedEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long userId;
    private String username;

    @Column(nullable = false)
    private String action;

    private String entityType;
    private String entityId;

    @Column(columnDefinition = "text")
    private String previousValue;

    @Column(columnDefinition = "text")
    private String newValue;

    private String ipAddress;

    @Column(name = "branch_id", length = 120)
    private String branchId;

    @Column(name = "correlation_id", length = 64)
    private String correlationId;

    @Column(name = "outcome", length = 24)
    private String outcome;

    @CreationTimestamp
    private LocalDateTime timestamp;
}

