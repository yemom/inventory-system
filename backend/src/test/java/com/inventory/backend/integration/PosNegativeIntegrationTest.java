package com.inventory.backend.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inventory.backend.base.BaseIntegrationTest;
import com.inventory.backend.dto.CreateProductRequest;
import com.inventory.backend.dto.CreateSaleOrderItem;
import com.inventory.backend.dto.CreateSaleOrderRequest;
import com.inventory.backend.model.Branch;
import com.inventory.backend.model.Category;
import com.inventory.backend.model.Organization;
import com.inventory.backend.model.User;
import com.inventory.backend.model.UserStatus;
import com.inventory.backend.model.Warehouse;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import com.inventory.backend.repository.BranchRepository;
import com.inventory.backend.repository.CategoryRepository;
import com.inventory.backend.repository.OrganizationRepository;
import com.inventory.backend.repository.ProductRepository;
import com.inventory.backend.repository.UserRepository;
import com.inventory.backend.repository.WarehouseRepository;
import com.inventory.backend.service.ProductService;
import com.inventory.backend.tenant.TenantContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * POS must refuse bad context and bad business input with structured errors.
 * No failed request may create a sale, move stock or write a payment.
 */
class PosNegativeIntegrationTest extends BaseIntegrationTest {

    private static final String PASSWORD = "NegativePos#2026-Secure";

    @Autowired private BranchRepository branchRepository;
    @Autowired private WarehouseRepository warehouseRepository;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private ProductService productService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private PlatformTransactionManager transactionManager;
    @PersistenceContext private EntityManager entityManager;
    @Autowired private ObjectMapper json;

    private <T> T inTenant(String tenantId, Supplier<T> work) {
        return TenantContext.callAs(tenantId, () -> {
            TransactionTemplate tx = new TransactionTemplate(transactionManager);
            tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            return tx.execute(status -> work.get());
        });
    }

    private String adminToken;
    private Branch branch;
    private Warehouse warehouse;

    @BeforeEach
    void seed() throws Exception {
        adminToken = loginAsSuperAdmin();
        branch = branchRepository.findById("default-main").orElseThrow();
        warehouse = warehouseRepository.findById(branch.getDefaultSellingWarehouse().getId()).orElseThrow();
    }

    @Test
    @DisplayName("a user without an assigned branch gets an actionable conflict")
    void userWithoutBranchCannotGetPosContext() throws Exception {
        String email = "nobranch." + UUID.randomUUID().toString().substring(0, 8) + "@stockflow.local";
        User user = new User();
        user.setUsername(email.substring(0, email.indexOf('@')));
        user.setFirstName("No");
        user.setLastName("Branch");
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(PASSWORD));
        user.setStatus(UserStatus.ACTIVE);
        user.setTenantId("default");
        user.setRole(role("CASHIER"));
        userRepository.save(user);

        String token = login(email, PASSWORD);
        var body = json.readTree(mockMvc.perform(get("/api/v1/sales/pos-context")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isConflict()).andReturn().getResponse().getContentAsString());
        org.junit.jupiter.api.Assertions.assertEquals("NO_ASSIGNED_BRANCH", body.path("code").asText());
    }

    @Test
    @DisplayName("an inactive branch cannot ring sales")
    void inactiveBranchCannotGetPosContext() throws Exception {
        branch.setActive(false);
        branchRepository.saveAndFlush(branch);
        try {
            var body = json.readTree(mockMvc.perform(get("/api/v1/sales/pos-context")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isConflict()).andReturn().getResponse().getContentAsString());
            org.junit.jupiter.api.Assertions.assertEquals("BRANCH_DISABLED", body.path("code").asText());
        } finally {
            branch.setActive(true);
            branchRepository.saveAndFlush(branch);
        }
    }

    @Test
    @DisplayName("a warehouse not permitted for sales is refused")
    void nonSellingWarehouseCannotGetPosContext() throws Exception {
        warehouse.setSellingEnabled(false);
        warehouseRepository.saveAndFlush(warehouse);
        try {
            var body = json.readTree(mockMvc.perform(get("/api/v1/sales/pos-context")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isConflict()).andReturn().getResponse().getContentAsString());
            org.junit.jupiter.api.Assertions.assertEquals("WAREHOUSE_NOT_SELLING", body.path("code").asText());
        } finally {
            warehouse.setSellingEnabled(true);
            warehouseRepository.saveAndFlush(warehouse);
        }
    }

    @Test
    @DisplayName("a warehouse from another organization cannot be the default selling warehouse")
    void crossOrganizationWarehouseIsRefused() throws Exception {
        String tenant = "other-" + UUID.randomUUID().toString().substring(0, 8);
        Long foreignId = inTenant(tenant, () -> {
            Organization org = new Organization();
            org.setTenantId(tenant);
            org.setName("Other org");
            org.setSlug(tenant);
            organizationRepository.save(org);

            Warehouse w = new Warehouse();
            w.setName("Foreign warehouse " + tenant);
            w.setActive(true);
            w.setSellingEnabled(true);
            return warehouseRepository.saveAndFlush(w).getId();
        });

        inTenant("default", () -> {
            jdbcTemplate.update("UPDATE branches SET default_selling_warehouse_id = ? WHERE id = ?",
                    foreignId, branch.getId());
            return null;
        });
        entityManager.clear();
        try {
            mockMvc.perform(get("/api/v1/sales/pos-context")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().is4xxClientError());
        } finally {
            inTenant("default", () -> {
                jdbcTemplate.update("UPDATE branches SET default_selling_warehouse_id = ? WHERE id = ?",
                        warehouse.getId(), branch.getId());
                return null;
            });
            entityManager.clear();
            inTenant(tenant, () -> {
                jdbcTemplate.update("DELETE FROM warehouses WHERE id = ?", foreignId);
                jdbcTemplate.update("DELETE FROM organizations WHERE tenant_id = ?", tenant);
                return null;
            });
        }
    }

    @Test
    @DisplayName("a product from another organization cannot be sold")
    void crossOrganizationProductIsRefused() throws Exception {
        String tenant = "other-" + UUID.randomUUID().toString().substring(0, 8);
        Long foreignProductId = inTenant(tenant, () -> {
            Organization org = new Organization();
            org.setTenantId(tenant);
            org.setName("Other org");
            org.setSlug(tenant);
            organizationRepository.save(org);

            Category cat = new Category();
            cat.setName("Other category " + tenant);
            Long catId = categoryRepository.saveAndFlush(cat).getId();

            CreateProductRequest p = new CreateProductRequest();
            p.setSku("FOREIGN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
            p.setName("Foreign product");
            p.setCategoryId(catId);
            p.setSellingPrice(new BigDecimal("100.00"));
            p.setPurchasePrice(new BigDecimal("60.00"));
            p.setInitialQuantity(10);
            return productService.createProduct(p).getId();
        });

        long beforeSales = saleOrderRepository.count();
        try {
            mockMvc.perform(post("/api/v1/sales")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(sale(foreignProductId, 1,
                                    new BigDecimal("100.00"), null, "CASH", null))))
                    .andExpect(status().is4xxClientError());
            assertEquals(beforeSales, saleOrderRepository.count(),
                    "cross-organization sale must not create an order");
        } finally {
            inTenant(tenant, () -> {
                jdbcTemplate.update("DELETE FROM stock_movements WHERE product_id = ?", foreignProductId);
                jdbcTemplate.update("DELETE FROM warehouse_stock WHERE product_id = ?", foreignProductId);
                jdbcTemplate.update("DELETE FROM products WHERE id = ?", foreignProductId);
                jdbcTemplate.update("DELETE FROM categories WHERE tenant_id = ?", tenant);
                jdbcTemplate.update("DELETE FROM warehouses WHERE tenant_id = ?", tenant);
                jdbcTemplate.update("DELETE FROM organizations WHERE tenant_id = ?", tenant);
                return null;
            });
        }
    }

    @Test
    @DisplayName("an inactive product cannot be sold")
    void inactiveProductIsRefused() throws Exception {
        Long productId = product("INACTIVE");
        productRepository.findById(productId).ifPresent(p -> {
            p.setActive(false);
            productRepository.saveAndFlush(p);
        });
        mockMvc.perform(post("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(sale(productId, 1,
                                new BigDecimal("100.00"), null, "CASH", null))))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("invalid quantity, payment method and insufficient cash are refused")
    void invalidSaleInputIsRefused() throws Exception {
        Long productId = product("INPUT");
        mockMvc.perform(post("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(sale(productId, 0,
                                new BigDecimal("100.00"), null, "CASH", null))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(sale(productId, 1,
                                new BigDecimal("100.00"), null, "BITCOIN", null))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(sale(productId, 1,
                                new BigDecimal("100.00"), null, "CASH", new BigDecimal("1")))))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("a cashier cannot apply a discount above the authorized limit")
    void unauthorizedDiscountIsRefused() throws Exception {
        Long productId = product("DISCOUNT");
        String email = "cashier." + UUID.randomUUID().toString().substring(0, 8) + "@stockflow.local";
        User cashier = new User();
        cashier.setUsername(email.substring(0, email.indexOf('@')));
        cashier.setFirstName("Discount");
        cashier.setLastName("Tester");
        cashier.setEmail(email);
        cashier.setPasswordHash(passwordEncoder.encode(PASSWORD));
        cashier.setStatus(UserStatus.ACTIVE);
        cashier.setTenantId("default");
        cashier.setBranchEntity(branch);
        cashier.setRole(role("CASHIER"));
        userRepository.save(cashier);
        String token = login(email, PASSWORD);

        var body = json.readTree(mockMvc.perform(post("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(sale(productId, 1,
                                new BigDecimal("100.00"), new BigDecimal("30"), "CASH", new BigDecimal("100")))))
                .andExpect(status().isConflict()).andReturn().getResponse().getContentAsString());
        org.junit.jupiter.api.Assertions.assertEquals("DISCOUNT_NOT_AUTHORIZED", body.path("code").asText());
    }

    @Test
    @DisplayName("a duplicate submission creates exactly one sale")
    void duplicateSubmissionIsIdempotent() throws Exception {
        Long productId = product("DUP");
        String key = UUID.randomUUID().toString();
        CreateSaleOrderRequest request = sale(productId, 1, new BigDecimal("100.00"), null, "CASH", new BigDecimal("100"));
        request.setIdempotencyKey(key);
        String body = json.writeValueAsString(request);
        mockMvc.perform(post("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
        org.junit.jupiter.api.Assertions.assertEquals(1, saleOrderCount(key));
    }

    // helpers

    @Autowired
    private com.inventory.backend.repository.SaleOrderRepository saleOrderRepository;

    private long saleOrderCount(String key) {
        return saleOrderRepository.findAll().stream().filter(s -> key.equals(s.getIdempotencyKey())).count();
    }

    private com.inventory.backend.model.Role role(String name) {
        return roleRepository.findByName(name).orElseThrow();
    }

    @Autowired
    private com.inventory.backend.repository.RoleRepository roleRepository;

    private Long product(String label) {
        CreateProductRequest p = new CreateProductRequest();
        p.setSku("NEG-" + label + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        p.setName("Negative test product");
        p.setCategoryId(categoryRepository.findAll().stream().findFirst().orElseThrow().getId());
        p.setSellingPrice(new BigDecimal("100.00"));
        p.setPurchasePrice(new BigDecimal("60.00"));
        p.setInitialQuantity(50);
        return productService.createProduct(p).getId();
    }

    private CreateSaleOrderRequest sale(Long productId, int quantity, BigDecimal unitPrice,
                                        BigDecimal discount, String method, BigDecimal received) {
        CreateSaleOrderItem item = new CreateSaleOrderItem();
        item.setProductId(productId);
        item.setQuantity(quantity);
        item.setUnitPrice(unitPrice);
        CreateSaleOrderRequest req = new CreateSaleOrderRequest();
        req.setItems(List.of(item));
        req.setDiscount(discount);
        req.setPaymentMethod(method);
        req.setPaymentStatus("PAID");
        req.setAmountReceived(received);
        req.setIdempotencyKey(UUID.randomUUID().toString());
        return req;
    }
}
