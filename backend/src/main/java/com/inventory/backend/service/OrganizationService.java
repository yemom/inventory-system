package com.inventory.backend.service;

import com.inventory.backend.dto.BranchCreateRequest;
import com.inventory.backend.dto.OrganizationProvisionRequest;
import com.inventory.backend.exception.BusinessRuleViolationException;
import com.inventory.backend.model.Branch;
import com.inventory.backend.model.Organization;
import com.inventory.backend.model.Warehouse;
import com.inventory.backend.repository.BranchRepository;
import com.inventory.backend.repository.OrganizationRepository;
import com.inventory.backend.repository.WarehouseRepository;
import com.inventory.backend.tenant.TenantContext;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OrganizationService {
    private final JdbcTemplate jdbcTemplate;
    private final PasswordEncoder passwordEncoder;
    private final BranchRepository branchRepository;
    private final WarehouseRepository warehouseRepository;
    private final OrganizationRepository organizationRepository;
    private final AuditLogService auditLogService;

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
        auditLogService.log(null, "system", "BRANCH_CREATED", "BRANCH", id,
                "Created branch " + code + " (" + request.name().trim() + ")");
        return Map.of("id", id, "tenantId", tenantId, "code", code, "name", request.name().trim(), "active", true);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> currentOrganization() {
        String tenantId = TenantContext.getCurrentTenantId();
        return jdbcTemplate.queryForMap("""
                select tenant_id as "tenantId", name, slug, currency, timezone, active,
                       strict_maker_checker as "strictMakerChecker"
                from organizations where tenant_id = ?
                """, tenantId);
    }

    @Transactional
    public Map<String, Object> updateStrictMakerChecker(boolean strictMakerChecker) {
        String tenantId = TenantContext.getCurrentTenantId();
        Organization org = organizationRepository.findById(tenantId)
                .orElseThrow(() -> new EntityNotFoundException("Organization not found: " + tenantId));
        boolean previous = org.isStrictMakerChecker();
        org.setStrictMakerChecker(strictMakerChecker);
        organizationRepository.save(org);
        auditLogService.logChange(null, "system", "ORG_SECURITY_UPDATED", "ORGANIZATION", tenantId,
                "strictMakerChecker=" + previous, "strictMakerChecker=" + strictMakerChecker, "SUCCESS");
        return currentOrganization();
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> branches() {
        return jdbcTemplate.queryForList("""
                select b.id, b.tenant_id as "tenantId", b.code, b.name, b.address, b.phone, b.active,
                       b.selling_enabled as "sellingEnabled",
                       b.default_selling_warehouse_id as "defaultSellingWarehouseId",
                       w.name as "defaultSellingWarehouseName",
                       (w.id is not null and w.active and w.selling_enabled and not w.is_deleted
                        and w.branch_id = b.id and w.tenant_id = b.tenant_id) as "defaultSellingWarehouseValid"
                from branches b
                left join warehouses w on w.id = b.default_selling_warehouse_id and w.tenant_id = b.tenant_id
                where b.tenant_id = ?
                order by b.name, b.code
                """, TenantContext.getCurrentTenantId());
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> eligibleSellingWarehouses(String branchId) {
        String tenantId = TenantContext.getCurrentTenantId();
        branchRepository.findByIdAndTenantId(branchId, tenantId)
                .orElseThrow(() -> new EntityNotFoundException("Branch not found: " + branchId));
        return jdbcTemplate.queryForList("""
                select id, name, location, active, selling_enabled as "sellingEnabled",
                       branch_id as "branchId"
                from warehouses
                where tenant_id = ? and branch_id = ? and active = true
                  and selling_enabled = true and is_deleted = false
                order by name, id
                """, tenantId, branchId);
    }

    @Transactional
    public Map<String, Object> setDefaultSellingWarehouse(String branchId, Long warehouseId) {
        String tenantId = TenantContext.getCurrentTenantId();
        if (warehouseId == null) {
            throw new IllegalArgumentException("warehouseId is required");
        }
        Branch branch = branchRepository.findByIdAndTenantId(branchId, tenantId)
                .orElseThrow(() -> new EntityNotFoundException("Branch not found: " + branchId));

        Warehouse warehouse = warehouseRepository.findById(warehouseId)
                .filter(w -> Objects.equals(tenantId, w.getTenantId()))
                .orElseThrow(() -> new EntityNotFoundException("Warehouse not found: " + warehouseId));

        if (warehouse.isDeleted()) {
            throw new BusinessRuleViolationException("INVALID_SELLING_WAREHOUSE",
                    "Deleted warehouses cannot be set as a default selling warehouse.");
        }
        if (!warehouse.isActive() || !warehouse.isSellingEnabled()) {
            throw new BusinessRuleViolationException("INVALID_SELLING_WAREHOUSE",
                    "Default selling warehouse must be active and enabled for selling.");
        }
        String warehouseBranchId = warehouse.getBranch() != null ? warehouse.getBranch().getId() : null;
        if (!Objects.equals(branchId, warehouseBranchId)) {
            throw new BusinessRuleViolationException("WAREHOUSE_BRANCH_MISMATCH",
                    "Selected warehouse belongs to a different branch.");
        }

        Long previousWarehouseId = branch.getDefaultSellingWarehouse() != null
                ? branch.getDefaultSellingWarehouse().getId() : null;
        branch.setDefaultSellingWarehouse(warehouse);
        branchRepository.saveAndFlush(branch);
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        String actorName = auth != null && auth.getName() != null ? auth.getName() : "system";
        auditLogService.logChange(null, actorName, "BRANCH_DEFAULT_WAREHOUSE_UPDATED", "BRANCH", branch.getId(),
                String.valueOf(previousWarehouseId), String.valueOf(warehouse.getId()), "SUCCESS");

        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("id", branch.getId());
        result.put("tenantId", branch.getTenantId());
        result.put("code", branch.getCode());
        result.put("name", branch.getName());
        result.put("address", branch.getAddress());
        result.put("phone", branch.getPhone());
        result.put("active", branch.isActive());
        result.put("sellingEnabled", branch.isSellingEnabled());
        result.put("defaultSellingWarehouseId", warehouse.getId());
        result.put("defaultSellingWarehouseName", warehouse.getName());
        result.put("defaultSellingWarehouseValid", true);
        return result;
    }

    private long count(String sql, Object... args) {
        Long count = jdbcTemplate.queryForObject(sql, Long.class, args);
        return count == null ? 0 : count;
    }
}
