package com.inventory.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.TenantId;

/** Shared discriminator for business records owned by one StockFlow organization. */
@MappedSuperclass
@Getter
@Setter
public abstract class TenantScopedEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false, length = 100,
            columnDefinition = "varchar(100) default 'default'")
    private String tenantId;
}
