package com.inventory.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/** Tenant registry. The tenant id is the organization id used in JWT claims. */
@Entity
@Table(name = "organizations")
@Getter
@Setter
@NoArgsConstructor
public class Organization {
    @Id
    @Column(name = "tenant_id", nullable = false, updatable = false, length = 100)
    private String tenantId;

    @Column(nullable = false, length = 180)
    private String name;

    @Column(nullable = false, unique = true, length = 80)
    private String slug;

    @Column(nullable = false, length = 3)
    private String currency = "ETB";

    @Column(nullable = false, length = 80)
    private String timezone = "Africa/Addis_Ababa";

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "strict_maker_checker", nullable = false, columnDefinition = "boolean default false")
    private boolean strictMakerChecker = false;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
