package com.inventory.backend.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "crm_leads",
        uniqueConstraints = @UniqueConstraint(name = "uk_crm_lead_tenant_number",
                columnNames = {"tenant_id", "lead_number"}))
@Getter
@Setter
@NoArgsConstructor
public class CrmLead extends TenantScopedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "lead_number", nullable = false, length = 80)
    private String leadNumber;

    @Column(name = "contact_name", nullable = false, length = 200)
    private String contactName;

    @Column(name = "company_name", length = 200)
    private String companyName;

    @Column(length = 255)
    private String email;

    @Column(length = 80)
    private String phone;

    @Column(length = 60)
    private String source;

    @Column(nullable = false, length = 24)
    private String status = "NEW";

    @Column(name = "expected_value", nullable = false, precision = 15, scale = 2)
    private BigDecimal expectedValue = BigDecimal.ZERO;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_to_id")
    private User assignedTo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id")
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id")
    private Branch branch;

    @Column(length = 2000)
    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
