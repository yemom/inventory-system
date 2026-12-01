package com.inventory.backend.service;

import com.inventory.backend.dto.BranchCreateRequest;
import com.inventory.backend.dto.OrganizationProvisionRequest;
import com.inventory.backend.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OrganizationService {
    private final JdbcTemplate jdbcTemplate;
    private final PasswordEncoder passwordEncoder;

    /** Provisioning is intentionally one transaction so a partial organization can never be activated. */
    @Transactional
    public Map<String, Object> provision(OrganizationProvisionRequest request) {
        String tenantId = UUID.randomUUID().toString();
        String mainBranchId = tenantId + ":main";
        String warehouseName = request.slug() + " Main Warehouse";
        String currency = request.currency() == null || request.currency().isBlank() ? "ETB" : request.currency();

        if (count("select count(*) from organizations where slug = ?", request.slug()) > 0) {
            throw new IllegalArgumentException("Organization slug is already in use");
        }
        if (count("select count(*) from users where lower(username) = lower(?) or lower(email) = lower(?)",
                request.adminUsername(), request.adminEmail()) > 0) {
            throw new IllegalArgumentException("The initial administrator username or email is already in use");
        }

        jdbcTemplate.update("""
                insert into organizations (tenant_id, name, slug, currency, timezone, active, created_at)
                values (?, ?, ?, ?, ?, true, now())
                """, tenantId, request.name().trim(), request.slug(), currency, request.timezone());
        jdbcTemplate.update("""
                insert into branches (id, tenant_id, organization_tenant_id, code, name, active, selling_enabled)
                values (?, ?, ?, 'MAIN', 'Main Branch', true, true)
                """, mainBranchId, tenantId, tenantId);

        Long roleId = jdbcTemplate.queryForObject(
                "select id from roles where name = 'SUPER_ADMIN'", Long.class);
        jdbcTemplate.update("""
                insert into warehouses (name, active, selling_enabled, is_deleted, branch_id, tenant_id,
                                        created_at, updated_at)
                values (?, true, true, false, ?, ?, now(), now())
                """, warehouseName, mainBranchId, tenantId);
        Long mainWarehouseId = jdbcTemplate.queryForObject("""
                select id from warehouses
                where tenant_id = ? and branch_id = ? and name = ?
                order by id desc limit 1
                """, Long.class, tenantId, mainBranchId, warehouseName);
        jdbcTemplate.update("""
                update branches set default_selling_warehouse_id = ?
                where id = ? and tenant_id = ?
                """, mainWarehouseId, mainBranchId, tenantId);
        jdbcTemplate.update("""
                insert into categories (name, description, tenant_id)
                values ('General', 'Default product category', ?)
                """, tenantId);
        jdbcTemplate.update("""
                insert into users (username, first_name, last_name, email, password_hash, tenant_id,
                                  role_id, branch, branch_id, warehouse, status,
                                  password_reset_required, is_deleted, created_at, updated_at)
                values (?, ?, ?, ?, ?, ?, ?, 'Main Branch', ?, ?, 'ACTIVE', false, false, now(), now())
                """, request.adminUsername().trim(), request.adminFirstName().trim(),
                request.adminLastName().trim(), request.adminEmail().trim().toLowerCase(),
                passwordEncoder.encode(request.adminPassword()), tenantId, roleId, mainBranchId, warehouseName);

        return Map.of("tenantId", tenantId, "name", request.name().trim(), "slug", request.slug(),
                "currency", currency, "timezone", request.timezone(), "mainBranchId", mainBranchId,
                "initialAdminEmail", request.adminEmail().trim().toLowerCase());
    }

    @Transactional
    public Map<String, Object> createBranch(BranchCreateRequest request) {
        String tenantId = TenantContext.getCurrentTenantId();
        String code = request.code().trim().toUpperCase();
        if (count("select count(*) from branches where tenant_id = ? and upper(code) = upper(?)",
                tenantId, code) > 0) {
            throw new IllegalArgumentException("Branch code is already in use for this organization");
        }
        String id = tenantId + ":" + UUID.randomUUID();
        jdbcTemplate.update("""
                insert into branches (id, tenant_id, organization_tenant_id, code, name, address, phone,
                                      active, selling_enabled)
                values (?, ?, ?, ?, ?, ?, ?, true, true)
                """, id, tenantId, tenantId, code, request.name().trim(), request.address(), request.phone());
        return Map.of("id", id, "tenantId", tenantId, "code", code, "name", request.name().trim(), "active", true);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> currentOrganization() {
        String tenantId = TenantContext.getCurrentTenantId();
        return jdbcTemplate.queryForMap("""
                select tenant_id as "tenantId", name, slug, currency, timezone, active
                from organizations where tenant_id = ?
                """, tenantId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> branches() {
        return jdbcTemplate.queryForList("""
                select id, tenant_id as "tenantId", code, name, address, phone, active
                from branches where tenant_id = ? order by name, code
                """, TenantContext.getCurrentTenantId());
    }

    private long count(String sql, Object... args) {
        Long count = jdbcTemplate.queryForObject(sql, Long.class, args);
        return count == null ? 0 : count;
    }
}
