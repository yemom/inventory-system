package com.inventory.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "branches", uniqueConstraints = @UniqueConstraint(name = "uk_branch_tenant_code", columnNames = {"tenant_id", "code"}))
@Getter
@Setter
@NoArgsConstructor
public class Branch extends TenantScopedEntity {
    @Id
    @Column(length = 120)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_tenant_id", nullable = false)
    private Organization organization;

    @Column(nullable = false, length = 40)
    private String code;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(length = 255)
    private String address;

    @Column(length = 80)
    private String phone;

    @Column(nullable = false)
    private boolean active = true;

    /** Whether this branch may ring sales. Inactive or non-selling branches cannot start a POS sale. */
    @Column(nullable = false)
    private boolean sellingEnabled = true;

    /**
     * Configured default selling warehouse for this branch.
     *
     * <p>POS sales are taken from this warehouse automatically; it must belong to
     * this branch, the same organization, be active, not deleted and be sales-permitted.
     * When null or invalid, no POS sale can start until an administrator configures one.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "default_selling_warehouse_id")
    private Warehouse defaultSellingWarehouse;
}
