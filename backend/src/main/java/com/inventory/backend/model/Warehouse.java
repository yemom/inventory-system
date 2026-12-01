package com.inventory.backend.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.time.LocalDateTime;

@Entity
@Table(name = "warehouses", uniqueConstraints = @UniqueConstraint(name = "uk_warehouses_tenant_name", columnNames = {"tenant_id", "name"}))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Warehouse extends TenantScopedEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    private String location;
    private String managerName;
    private String contactPhone;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id")
    private Branch branch;
    
    private boolean active = true;

    /** Whether stock here may be sold. A warehouse can be active but non-selling (e.g. transit, quarantine). */
    @Column(nullable = false)
    private boolean sellingEnabled = true;

    /** Soft-delete marker. A deleted warehouse can neither hold nor sell stock and is never chosen for a sale. */
    @Column(nullable = false)
    private boolean isDeleted = false;

    @CreationTimestamp
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;
}
