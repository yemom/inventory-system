package com.inventory.backend.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.TenantId;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

@Entity
@Table(name = "users", uniqueConstraints = @UniqueConstraint(name = "uk_users_tenant_employee_id", columnNames = {"tenant_id", "employee_id"}))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class User {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String username;

    @Column(nullable = false)
    private String firstName;

    @Column(nullable = false)
    private String lastName;

    @Column(nullable = false, unique = true)
    private String email;

    private String phone;

    private String gender;

    private LocalDate dateOfBirth;

    @Column(length = 1000)
    private String address;

    private String profilePhotoUrl;

    @Column(name = "employee_id")
    private String employeeId;

    private String jobTitle;

    private String department;

    private String branch;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id")
    private Branch branchEntity;

    private String warehouse;

    /**
     * Tenant/organization ID for multi-tenancy.
     * Null means "default" tenant (single-tenant mode).
     */
    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false, length = 100,
            columnDefinition = "varchar(100) default 'default'")
    private String tenantId;

    private LocalDate dateJoined;

    @JsonIgnore
    @Column(nullable = false)
    private String passwordHash;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "role_id")
    private Role role;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
        name = "user_granted_permissions",
        joinColumns = @JoinColumn(name = "user_id"),
        inverseJoinColumns = @JoinColumn(name = "permission_id")
    )
    @Builder.Default
    private Set<Permission> grantedPermissions = new HashSet<>();

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
        name = "user_revoked_permissions",
        joinColumns = @JoinColumn(name = "user_id"),
        inverseJoinColumns = @JoinColumn(name = "permission_id")
    )
    @Builder.Default
    private Set<Permission> revokedPermissions = new HashSet<>();

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    @Builder.Default
    private UserStatus status = UserStatus.ACTIVE;

    private LocalDateTime lastLoginAt;

    @Builder.Default
    @Column(columnDefinition = "boolean default false")
    private Boolean passwordResetRequired = false;

    @Builder.Default
    @Column(columnDefinition = "boolean default false")
    private Boolean isDeleted = false;

    private LocalDateTime deletedAt;

    private Long deletedBy;

    @CreationTimestamp
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    public String getFullName() { return firstName + " " + lastName; }
    public boolean isActive() { return status == UserStatus.ACTIVE; }

    /**
     * Effective permissions for this user: (role permissions - revokedPermissions) + grantedPermissions.
     */
    public Set<Permission> getEffectivePermissions() {
        Set<Permission> effective = new HashSet<>();
        if (role != null && role.getPermissions() != null) {
            effective.addAll(role.getPermissions());
        }
        if (revokedPermissions != null && !revokedPermissions.isEmpty()) {
            Set<String> revokedNames = revokedPermissions.stream()
                    .map(Permission::getName)
                    .collect(Collectors.toSet());
            effective.removeIf(p -> revokedNames.contains(p.getName()));
        }
        if (grantedPermissions != null) {
            effective.addAll(grantedPermissions);
        }
        return effective;
    }
}
