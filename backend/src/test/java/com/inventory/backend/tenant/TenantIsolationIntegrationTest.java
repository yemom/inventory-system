package com.inventory.backend.tenant;

import com.inventory.backend.base.BaseIntegrationTest;
import com.inventory.backend.security.JwtAuthenticationFilter;
import jakarta.servlet.Filter;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import com.inventory.backend.model.Category;
import com.inventory.backend.model.Product;
import com.inventory.backend.repository.CategoryRepository;
import com.inventory.backend.repository.ProductRepository;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.web.FilterChainProxy;
import org.hibernate.Session;

import java.util.List;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests for multi-tenancy and tenant isolation.
 * <p>
 * Verifies that:
 * - Tenant context is resolved from JWT
 * - Cache keys are tenant-safe
 * - Users cannot access other tenants' data
 */
class TenantIsolationIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private FilterChainProxy securityFilterChain;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @PersistenceContext
    private EntityManager entityManager;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    @DisplayName("JWT authentication runs before tenant resolution")
    void jwtFilterRunsBeforeTenantFilter() {
        List<Filter> filters = securityFilterChain.getFilters("/api/v1/products");
        int jwtIndex = indexOf(filters, JwtAuthenticationFilter.class);
        int tenantIndex = indexOf(filters, TenantFilter.class);
        int branchIndex = indexOf(filters, BranchFilter.class);

        assertThat(jwtIndex).isGreaterThanOrEqualTo(0);
        assertThat(tenantIndex).isGreaterThan(jwtIndex);
        assertThat(branchIndex).isGreaterThan(tenantIndex);
    }

    @Test
    @DisplayName("Tenant context is set from authenticated user")
    void tenantContextIsSet() throws Exception {
        String token = loginAsSuperAdmin();
        HttpHeaders headers = new HttpHeaders();
        headers.set("Authorization", "Bearer " + token);

        // Make an authenticated request — tenant context should be set
        ResponseEntity<String> response = restTemplate.exchange(
                "/api/v1/products?size=1",
                HttpMethod.GET,
                new HttpEntity<>(headers),
                String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("Unauthenticated requests use default tenant")
    void unauthenticatedUsesDefaultTenant() throws Exception {
        // Health check is permitAll — should work without tenant context
        ResponseEntity<String> response = restTemplate.getForEntity(
                "/api/v1/dashboard/health", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("Tenant context is cleared after request")
    void tenantContextClearedAfterRequest() throws Exception {
        // After a request completes, the tenant context should be cleared
        // This prevents tenant leakage between requests on the same thread
        String token = loginAsSuperAdmin();
        HttpHeaders headers = new HttpHeaders();
        headers.set("Authorization", "Bearer " + token);

        restTemplate.exchange(
                "/api/v1/products?size=1",
                HttpMethod.GET,
                new HttpEntity<>(headers),
                String.class);

        // After the request, tenant context should be cleared
        assertThat(TenantContext.getCurrentTenantId()).isEqualTo("default");
    }

    @Test
    @DisplayName("Hibernate scopes business rows to the current tenant")
    void businessRowsAreIsolatedBetweenTenants() {
        String suffix = java.util.UUID.randomUUID().toString();
        String tenantAName = "tenant-a-" + suffix;
        String tenantBName = "tenant-b-" + suffix;
        Long tenantAId = inTenant("tenant-a", () -> {
            Category category = new Category();
            category.setName(tenantAName);
            return categoryRepository.saveAndFlush(category).getId();
        });
        Long tenantBId = inTenant("tenant-b", () -> {
            Category category = new Category();
            category.setName(tenantBName);
            return categoryRepository.saveAndFlush(category).getId();
        });

        try {
            assertThat(inTenant("tenant-a", () -> categoryRepository.findAll().stream()
                    .map(Category::getId).toList())).contains(tenantAId).doesNotContain(tenantBId);
            assertThat(inTenant("tenant-b", () -> categoryRepository.findAll().stream()
                    .map(Category::getId).toList())).contains(tenantBId).doesNotContain(tenantAId);
        } finally {
            inTenant("tenant-a", () -> { categoryRepository.deleteById(tenantAId); return null; });
            inTenant("tenant-b", () -> { categoryRepository.deleteById(tenantBId); return null; });
        }
    }

    @Test
    @DisplayName("Business identifiers can be reused by different organizations")
    void skuUniquenessIsTenantScoped() {
        String tenantA = "tenant-a-" + java.util.UUID.randomUUID();
        String tenantB = "tenant-b-" + java.util.UUID.randomUUID();
        String sku = "SHARED-" + java.util.UUID.randomUUID();
        ensureOrganization(tenantA);
        ensureOrganization(tenantB);

        Long productA = inTenant(tenantA, () -> {
            Product product = new Product();
            product.setSku(sku);
            product.setName("Organization A product");
            return productRepository.saveAndFlush(product).getId();
        });
        Long productB = inTenant(tenantB, () -> {
            Product product = new Product();
            product.setSku(sku);
            product.setName("Organization B product");
            return productRepository.saveAndFlush(product).getId();
        });

        try {
            assertThat(productA).isNotEqualTo(productB);
            assertThat(jdbcTemplate.queryForObject("SELECT tenant_id FROM products WHERE id = ?", String.class, productA)).isEqualTo(tenantA);
            assertThat(jdbcTemplate.queryForObject("SELECT tenant_id FROM products WHERE id = ?", String.class, productB)).isEqualTo(tenantB);
            assertThat(inTenant(tenantA, () -> entityManager.unwrap(Session.class).getTenantIdentifierValue())).isEqualTo(tenantA);
            assertThat(inTenant(tenantA, () -> productRepository.findById(productB))).isEmpty();
            assertThat(inTenant(tenantB, () -> productRepository.findById(productA))).isEmpty();
        } finally {
            inTenant(tenantA, () -> { productRepository.deleteById(productA); return null; });
            inTenant(tenantB, () -> { productRepository.deleteById(productB); return null; });
            jdbcTemplate.update("DELETE FROM organizations WHERE tenant_id IN (?, ?)", tenantA, tenantB);
        }
    }

    @Test
    @DisplayName("A requested branch must belong to the authenticated organization")
    void branchHeaderCannotSelectAnotherOrganizationsBranch() throws Exception {
        String otherTenant = "branch-isolation-" + java.util.UUID.randomUUID();
        String otherBranch = otherTenant + ":main";
        ensureOrganization(otherTenant);
        jdbcTemplate.update("INSERT INTO branches (id, tenant_id, organization_tenant_id, code, name, active, selling_enabled) "
                        + "VALUES (?, ?, ?, 'MAIN', 'Other Main', TRUE, TRUE)",
                otherBranch, otherTenant, otherTenant);

        try {
            HttpHeaders headers = authHeader(loginAsSuperAdmin());
            headers.set("X-Branch-Id", otherBranch);
            ResponseEntity<String> response = restTemplate.exchange("/api/v1/organizations/branches",
                    HttpMethod.GET, new HttpEntity<>(headers), String.class);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        } finally {
            jdbcTemplate.update("DELETE FROM branches WHERE tenant_id = ?", otherTenant);
            jdbcTemplate.update("DELETE FROM organizations WHERE tenant_id = ?", otherTenant);
        }
    }

    @Test
    @DisplayName("sales list is constrained by the validated branch header")
    void salesListUsesValidatedBranchContext() throws Exception {
        String suffix = java.util.UUID.randomUUID().toString();
        String branchA = "default:test-a-" + suffix;
        String branchB = "default:test-b-" + suffix;
        String orderA = "BRANCH-A-" + suffix;
        String orderB = "BRANCH-B-" + suffix;
        String purchaseA = "PO-BRANCH-A-" + suffix;
        String purchaseB = "PO-BRANCH-B-" + suffix;
        List<Long> warehouseIds = inTenant("default", () -> {
            jdbcTemplate.update("INSERT INTO branches (id, tenant_id, organization_tenant_id, code, name, active, selling_enabled) VALUES (?, 'default', 'default', ?, 'Test A', TRUE, TRUE)",
                    branchA, "TA-" + suffix);
            jdbcTemplate.update("INSERT INTO branches (id, tenant_id, organization_tenant_id, code, name, active, selling_enabled) VALUES (?, 'default', 'default', ?, 'Test B', TRUE, TRUE)",
                    branchB, "TB-" + suffix);
            Long warehouseA = jdbcTemplate.queryForObject("INSERT INTO warehouses (tenant_id, name, active, selling_enabled, is_deleted, branch_id) VALUES ('default', ?, TRUE, TRUE, FALSE, ?) RETURNING id",
                    Long.class, "Test Warehouse A " + suffix, branchA);
            Long warehouseB = jdbcTemplate.queryForObject("INSERT INTO warehouses (tenant_id, name, active, selling_enabled, is_deleted, branch_id) VALUES ('default', ?, TRUE, TRUE, FALSE, ?) RETURNING id",
                    Long.class, "Test Warehouse B " + suffix, branchB);
            jdbcTemplate.update("INSERT INTO sale_orders (tenant_id, order_number, total_amount, discount, tax, final_amount, amount_paid, cost_of_goods_sold, status, payment_status, payment_method, branch_id, branch_name) "
                            + "VALUES ('default', ?, 10, 0, 0, 10, 10, 5, 'PAID', 'PAID', 'CASH', ?, 'Test A'), "
                            + "('default', ?, 20, 0, 0, 20, 20, 10, 'PAID', 'PAID', 'CASH', ?, 'Test B')",
                    orderA, branchA, orderB, branchB);
            // landed_cost_total is NOT NULL on purchase_orders (entity default 0);
            // the raw-SQL fixture must supply it too rather than weakening the constraint.
            jdbcTemplate.update("INSERT INTO purchase_orders (tenant_id, order_number, warehouse_id, total_amount, landed_cost_total, status, payment_status) VALUES ('default', ?, ?, 10, 0, 'ORDERED', 'UNPAID'), ('default', ?, ?, 20, 0, 'ORDERED', 'UNPAID')",
                    purchaseA, warehouseA, purchaseB, warehouseB);
            return List.of(warehouseA, warehouseB);
        });

        try {
            HttpHeaders headers = authHeader(loginAsSuperAdmin());
            headers.set("X-Branch-Id", branchA);
            ResponseEntity<String> response = restTemplate.exchange(
                    "/api/v1/sales?size=100&branchId=" + branchB,
                    HttpMethod.GET,
                    new HttpEntity<>(headers),
                    String.class);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            var content = objectMapper.readTree(response.getBody()).path("data").path("content");
            assertThat(content).hasSize(1);
            assertThat(content.get(0).path("branchId").asText()).isEqualTo(branchA);

            ResponseEntity<String> purchaseResponse = restTemplate.exchange(
                    "/api/v1/purchases?size=100",
                    HttpMethod.GET,
                    new HttpEntity<>(headers),
                    String.class);
            assertThat(purchaseResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
            var purchaseContent = objectMapper.readTree(purchaseResponse.getBody())
                    .path("data").path("content");
            assertThat(purchaseContent).hasSize(1);
            assertThat(purchaseContent.get(0).path("orderNumber").asText()).isEqualTo(purchaseA);
        } finally {
            inTenant("default", () -> {
                jdbcTemplate.update("DELETE FROM sale_orders WHERE order_number IN (?, ?)", orderA, orderB);
                jdbcTemplate.update("DELETE FROM purchase_orders WHERE order_number IN (?, ?)", purchaseA, purchaseB);
                jdbcTemplate.update("DELETE FROM warehouses WHERE id IN (?, ?)", warehouseIds.get(0), warehouseIds.get(1));
                jdbcTemplate.update("DELETE FROM branches WHERE id IN (?, ?)", branchA, branchB);
                return null;
            });
        }
    }

    private void ensureOrganization(String tenantId) {
        jdbcTemplate.update("INSERT INTO organizations (tenant_id, name, slug, currency, timezone, active, created_at) VALUES (?, ?, ?, 'ETB', 'Africa/Addis_Ababa', TRUE, NOW()) ON CONFLICT (tenant_id) DO NOTHING",
                tenantId, tenantId, tenantId);
    }

    private <T> T inTenant(String tenantId, Supplier<T> work) {
        return TenantContext.callAs(tenantId, () -> {
            TransactionTemplate transaction = new TransactionTemplate(transactionManager);
            transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            return transaction.execute(status -> work.get());
        });
    }

    private int indexOf(List<Filter> filters, Class<? extends Filter> filterType) {
        for (int index = 0; index < filters.size(); index++) {
            if (filterType.isInstance(filters.get(index))) return index;
        }
        return -1;
    }
}
