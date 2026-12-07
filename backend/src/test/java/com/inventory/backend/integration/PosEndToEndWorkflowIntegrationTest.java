package com.inventory.backend.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.inventory.backend.base.BaseIntegrationTest;
import com.inventory.backend.dto.CreateProductRequest;
import com.inventory.backend.dto.CreateSaleOrderItem;
import com.inventory.backend.dto.CreateSaleOrderRequest;
import com.inventory.backend.model.Branch;
import com.inventory.backend.model.Category;
import com.inventory.backend.model.Organization;
import com.inventory.backend.model.Product;
import com.inventory.backend.model.Role;
import com.inventory.backend.model.User;
import com.inventory.backend.model.UserStatus;
import com.inventory.backend.model.Warehouse;
import com.inventory.backend.repository.BranchRepository;
import com.inventory.backend.repository.CategoryRepository;
import com.inventory.backend.repository.OrganizationRepository;
import com.inventory.backend.repository.ProductRepository;
import com.inventory.backend.repository.RoleRepository;
import com.inventory.backend.repository.UserRepository;
import com.inventory.backend.repository.WarehouseRepository;
import com.inventory.backend.repository.WarehouseStockRepository;
import com.inventory.backend.service.ProductService;
import com.inventory.backend.tenant.TenantContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PosEndToEndWorkflowIntegrationTest extends BaseIntegrationTest {

    private static final String USER_PASS = "PosFlow#2026-Strong";

    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private BranchRepository branchRepository;
    @Autowired private WarehouseRepository warehouseRepository;
    @Autowired private WarehouseStockRepository warehouseStockRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private ProductService productService;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private ObjectMapper json;
    @Autowired private TestRestTemplate restTemplate;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private PlatformTransactionManager transactionManager;

    @Test
    @DisplayName("Cashier and Super Admin POS context, warehouse configuration, and authorization rules")
    void cashierAndSuperAdminPosContextAndConfig() throws Exception {
        String adminToken = loginAsSuperAdmin();
        Organization defaultOrg = organizationRepository.findById("default").orElseThrow();
        Branch mainBranch = branchRepository.findById("default-main").orElseThrow();
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        Branch branchB = new Branch();
        branchB.setId("default:pos-b-" + suffix);
        branchB.setTenantId("default");
        branchB.setOrganization(defaultOrg);
        branchB.setCode("PB-" + suffix);
        branchB.setName("POS Branch B " + suffix);
        branchB.setActive(true);
        branchB.setSellingEnabled(true);
        branchRepository.saveAndFlush(branchB);

        Warehouse whB = warehouseRepository.saveAndFlush(Warehouse.builder()
                .name("POS WH B " + suffix).branch(branchB).active(true).sellingEnabled(true).isDeleted(false).build());
        Warehouse inactiveWhB = warehouseRepository.saveAndFlush(Warehouse.builder()
                .name("Inactive WH B " + suffix).branch(branchB).active(false).sellingEnabled(true).isDeleted(false).build());
        Warehouse mainWh = mainBranch.getDefaultSellingWarehouse();

        User cashier = createUser("cashier_" + suffix, "CASHIER", mainBranch);
        String cashierToken = login(cashier.getEmail(), USER_PASS);

        // Cashier cannot configure default selling warehouse (403)
        mockMvc.perform(put("/api/v1/organizations/branches/{branchId}/default-selling-warehouse", branchB.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cashierToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("warehouseId", whB.getId()))))
                .andExpect(status().isForbidden());

        // Admin cannot assign warehouse from another branch
        mockMvc.perform(put("/api/v1/organizations/branches/{branchId}/default-selling-warehouse", branchB.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("warehouseId", mainWh.getId()))))
                .andExpect(status().isConflict());

        // Admin cannot assign inactive warehouse
        mockMvc.perform(put("/api/v1/organizations/branches/{branchId}/default-selling-warehouse", branchB.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("warehouseId", inactiveWhB.getId()))))
                .andExpect(status().isConflict());

        // Eligible warehouses endpoint filters out inactive warehouses
        String eligibleJson = mockMvc.perform(get("/api/v1/organizations/branches/{branchId}/eligible-warehouses", branchB.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(eligibleJson).contains(whB.getName()).doesNotContain(inactiveWhB.getName());

        // Admin configures whB as default selling warehouse for branchB
        mockMvc.perform(put("/api/v1/organizations/branches/{branchId}/default-selling-warehouse", branchB.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("warehouseId", whB.getId()))))
                .andExpect(status().isOk());

        // All-branches warehouse listing returns warehouses across branches even with X-Branch-Id set
        String allWhJson = mockMvc.perform(get("/api/v1/warehouses")
                        .param("allBranches", "true")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .header("X-Branch-Id", branchB.getId()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(allWhJson).contains(whB.getName(), mainWh.getName());

        // Super Admin without an assigned branch fails with NO_ASSIGNED_BRANCH until branch is selected
        User unbranchedAdmin = createUser("admin_nobranch_" + suffix, "SUPER_ADMIN", null);
        String unbranchedToken = login(unbranchedAdmin.getEmail(), USER_PASS);
        String noBranchRes = mockMvc.perform(get("/api/v1/sales/pos-context")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + unbranchedToken))
                .andExpect(status().isConflict())
                .andReturn().getResponse().getContentAsString();
        assertThat(json.readTree(noBranchRes).path("code").asText()).isEqualTo("NO_ASSIGNED_BRANCH");

        // Selecting authorized Branch B via X-Branch-Id resolves Branch B & whB for Super Admin
        String selectedRes = mockMvc.perform(get("/api/v1/sales/pos-context")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + unbranchedToken)
                        .header("X-Branch-Id", branchB.getId()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode selectedCtx = json.readTree(selectedRes).path("data");
        assertThat(selectedCtx.path("branch").path("id").asText()).isEqualTo(branchB.getId());
        assertThat(selectedCtx.path("warehouse").path("id").asLong()).isEqualTo(whB.getId());

        // Cashier resolves Main Branch & Main Warehouse automatically
        String cashierCtxRes = mockMvc.perform(get("/api/v1/sales/pos-context")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cashierToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode cashierCtx = json.readTree(cashierCtxRes).path("data");
        assertThat(cashierCtx.path("branch").path("id").asText()).isEqualTo(mainBranch.getId());
        assertThat(cashierCtx.path("warehouse").path("id").asLong()).isEqualTo(mainWh.getId());
    }

    @Test
    @DisplayName("Product catalog filters by search, barcode, category, active, warehouse stock, and organization")
    void productCatalogFilteringAndIsolation() throws Exception {
        String adminToken = loginAsSuperAdmin();
        Branch mainBranch = branchRepository.findById("default-main").orElseThrow();
        Organization defaultOrg = organizationRepository.findById("default").orElseThrow();
        Warehouse mainWh = mainBranch.getDefaultSellingWarehouse();
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        Branch branchB = new Branch();
        branchB.setId("default:cat-b-" + suffix);
        branchB.setTenantId("default");
        branchB.setOrganization(defaultOrg);
        branchB.setCode("CB-" + suffix);
        branchB.setName("Catalog Branch B " + suffix);
        branchB.setActive(true);
        branchB.setSellingEnabled(true);
        branchRepository.saveAndFlush(branchB);
        Warehouse whB = warehouseRepository.saveAndFlush(Warehouse.builder()
                .name("Cat WH B " + suffix).branch(branchB).active(true).sellingEnabled(true).isDeleted(false).build());

        Category catA = categoryRepository.saveAndFlush(Category.builder().name("CatAlpha-" + suffix).build());
        Category catB = categoryRepository.saveAndFlush(Category.builder().name("CatBeta-" + suffix).build());

        Long p1Id = createProduct("SKU1-" + suffix, "BAR1-" + suffix, "Alpha Laptop " + suffix, catA.getId(), "500.00", 8, mainWh.getId());
        Long p2Id = createProduct("SKU2-" + suffix, "BAR2-" + suffix, "Beta Cable " + suffix, catB.getId(), "25.00", 0, mainWh.getId());
        Long pInactiveId = createProduct("SKU3-" + suffix, "BAR3-" + suffix, "Alpha Retired " + suffix, catA.getId(), "100.00", 5, mainWh.getId());
        Product inactiveP = productRepository.findById(pInactiveId).orElseThrow();
        inactiveP.setActive(false);
        productRepository.saveAndFlush(inactiveP);

        // Create foreign org product
        String foreignTenant = "foreign-" + suffix;
        Long foreignProductId = inNewTenant(foreignTenant, () -> {
            Organization fOrg = new Organization();
            fOrg.setTenantId(foreignTenant);
            fOrg.setName("Foreign Org " + suffix);
            fOrg.setSlug(foreignTenant);
            organizationRepository.saveAndFlush(fOrg);
            Category fCat = categoryRepository.saveAndFlush(Category.builder().name("Foreign Cat").build());
            return createProduct("FSKU-" + suffix, "FBAR-" + suffix, "Foreign Secret Product", fCat.getId(), "99.00", 10, null);
        });

        try {
            // Search by trimmed barcode + active=true + categoryId
            String res = mockMvc.perform(get("/api/v1/products")
                            .param("warehouseId", String.valueOf(mainWh.getId()))
                            .param("categoryId", String.valueOf(catA.getId()))
                            .param("active", "true")
                            .param("search", "  BAR1-" + suffix + "  ")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            JsonNode page = json.readTree(res).path("data");
            assertThat(page.path("totalElements").asInt()).isEqualTo(1);
            JsonNode item = page.path("content").get(0);
            assertThat(item.path("id").asLong()).isEqualTo(p1Id);
            assertThat(item.path("quantity").asInt()).isEqualTo(8);
            assertThat(item.path("sellable").asBoolean()).isTrue();
            assertThat(res).doesNotContain("Foreign Secret Product");
            assertThat(res).doesNotContain("Alpha Retired");

            // Zero stock product in mainWh returns quantity=0 and sellable=false
            String zeroRes = mockMvc.perform(get("/api/v1/products")
                            .param("warehouseId", String.valueOf(mainWh.getId()))
                            .param("search", "SKU2-" + suffix)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            JsonNode zeroItem = json.readTree(zeroRes).path("data").path("content").get(0);
            assertThat(zeroItem.path("id").asLong()).isEqualTo(p2Id);
            assertThat(zeroItem.path("quantity").asInt()).isZero();
            assertThat(zeroItem.path("sellable").asBoolean()).isFalse();

            // Barcode lookup endpoint returns warehouse-scoped stock
            String barcodeRes = mockMvc.perform(get("/api/v1/products/barcode/{barcode}", "BAR1-" + suffix)
                            .param("warehouseId", String.valueOf(mainWh.getId()))
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertThat(json.readTree(barcodeRes).path("data").path("quantity").asInt()).isEqualTo(8);

            // Foreign barcode is not visible
            mockMvc.perform(get("/api/v1/products/barcode/{barcode}", "FBAR-" + suffix)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isNotFound());

            // Cashier assigned to Main Branch cannot query whB stock
            User cashier = createUser("cat_cashier_" + suffix, "CASHIER", mainBranch);
            String cashierToken = login(cashier.getEmail(), USER_PASS);
            mockMvc.perform(get("/api/v1/products")
                            .param("warehouseId", String.valueOf(whB.getId()))
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + cashierToken))
                    .andExpect(status().isBadRequest());
        } finally {
            inNewTenant(foreignTenant, () -> {
                jdbcTemplate.update("DELETE FROM stock_movements WHERE product_id = ?", foreignProductId);
                jdbcTemplate.update("DELETE FROM warehouse_stock WHERE product_id = ?", foreignProductId);
                jdbcTemplate.update("DELETE FROM products WHERE id = ?", foreignProductId);
                jdbcTemplate.update("DELETE FROM categories WHERE tenant_id = ?", foreignTenant);
                jdbcTemplate.update("DELETE FROM organizations WHERE tenant_id = ?", foreignTenant);
                return null;
            });
        }
    }

    @Test
    @DisplayName("Cashier checkout validates price, supports BANK, and persists branch/warehouse/ledger")
    void cashierCheckoutPriceAndBankFlow() throws Exception {
        Branch mainBranch = branchRepository.findById("default-main").orElseThrow();
        Warehouse mainWh = mainBranch.getDefaultSellingWarehouse();
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        User cashier = createUser("sell_cashier_" + suffix, "CASHIER", mainBranch);
        String cashierToken = login(cashier.getEmail(), USER_PASS);

        Category cat = categoryRepository.findAll().stream().findFirst().orElseThrow();
        Long productId = createProduct("BANK-" + suffix, "BBAR-" + suffix, "Bank Item " + suffix,
                cat.getId(), "200.00", 5, mainWh.getId());

        // Cashier cannot tamper with unitPrice
        CreateSaleOrderRequest tampered = saleRequest(productId, 1, new BigDecimal("10.00"), "CASH", new BigDecimal("20"));
        String tamperedRes = mockMvc.perform(post("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cashierToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(tampered)))
                .andExpect(status().isConflict())
                .andReturn().getResponse().getContentAsString();
        assertThat(json.readTree(tamperedRes).path("code").asText()).isEqualTo("PRICE_OVERRIDE_NOT_AUTHORIZED");

        // Valid BANK sale succeeds and reduces warehouse stock
        CreateSaleOrderRequest bankSale = saleRequest(productId, 2, new BigDecimal("200.00"), "BANK", null);
        String bankRes = mockMvc.perform(post("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cashierToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(bankSale)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        JsonNode saleData = json.readTree(bankRes).path("data");
        assertThat(saleData.path("paymentMethod").asText()).isEqualTo("BANK");
        assertThat(saleData.path("paymentStatus").asText()).isEqualTo("PAID");
        assertThat(saleData.path("branchId").asText()).isEqualTo(mainBranch.getId());
        assertThat(saleData.path("warehouseId").asLong()).isEqualTo(mainWh.getId());

        int remaining = warehouseStockRepository.findByProductIdAndWarehouseId(productId, mainWh.getId())
                .orElseThrow().getQuantity();
        assertThat(remaining).isEqualTo(3);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("Concurrent POS checkouts for the final unit never oversell")
    void concurrentCheckoutsPreventOverselling() throws Exception {
        String adminToken = loginAsSuperAdmin();
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        Long[] ids = new TransactionTemplate(transactionManager).execute(status -> {
            Branch mainBranch = branchRepository.findById("default-main").orElseThrow();
            Warehouse mainWh = mainBranch.getDefaultSellingWarehouse();
            Category cat = categoryRepository.findAll().stream().findFirst().orElseThrow();
            Long pId = createProduct("CONC-" + suffix, "CBAR-" + suffix, "Last Unit " + suffix,
                    cat.getId(), "100.00", 1, mainWh.getId());
            return new Long[]{pId, mainWh.getId()};
        });
        assertThat(ids).isNotNull();
        Long productId = ids[0];
        Long warehouseId = ids[1];

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<ResponseEntity<String>> task = () -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Concurrent POS requests did not align.");
                }
                HttpHeaders headers = authHeader(adminToken);
                headers.setContentType(MediaType.APPLICATION_JSON);
                CreateSaleOrderRequest req = saleRequest(productId, 1, new BigDecimal("100.00"), "CASH", new BigDecimal("150.00"));
                return restTemplate.exchange("/api/v1/sales", HttpMethod.POST,
                        new HttpEntity<>(json.writeValueAsString(req), headers), String.class);
            };
            var first = pool.submit(task);
            var second = pool.submit(task);
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            ResponseEntity<String> r1 = first.get(30, TimeUnit.SECONDS);
            ResponseEntity<String> r2 = second.get(30, TimeUnit.SECONDS);
            List<ResponseEntity<String>> responses = List.of(r1, r2);
            assertThat(responses.stream().filter(r -> r.getStatusCode().value() == 201).count()).isEqualTo(1L);
            ResponseEntity<String> rejected = responses.stream()
                    .filter(r -> r.getStatusCode().is4xxClientError())
                    .findFirst()
                    .orElseThrow();
            assertThat(rejected.getBody()).contains("Insufficient stock");

            Integer finalQty = jdbcTemplate.queryForObject(
                    "SELECT quantity FROM warehouse_stock WHERE product_id = ? AND warehouse_id = ?",
                    Integer.class, productId, warehouseId);
            assertThat(finalQty).isZero();
        } finally {
            start.countDown();
            pool.shutdownNow();
            TransactionTemplate cleanup = new TransactionTemplate(transactionManager);
            cleanup.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            cleanup.execute(status -> {
                jdbcTemplate.execute("TRUNCATE TABLE payments, journal_lines, journal_entries, "
                        + "sale_order_items, sale_orders, stock_movements CASCADE");
                jdbcTemplate.update("DELETE FROM warehouse_stock WHERE product_id = ?", productId);
                jdbcTemplate.update("DELETE FROM products WHERE id = ?", productId);
                return null;
            });
        }
    }

    private User createUser(String username, String roleName, Branch branch) {
        Role role = roleRepository.findByName(roleName).orElseThrow();
        User u = new User();
        u.setUsername(username);
        u.setFirstName("POS");
        u.setLastName("User");
        u.setEmail(username + "@stockflow.local");
        u.setPasswordHash(passwordEncoder.encode(USER_PASS));
        u.setRole(role);
        u.setStatus(UserStatus.ACTIVE);
        u.setTenantId("default");
        u.setBranchEntity(branch);
        if (branch != null) u.setBranch(branch.getName());
        return userRepository.saveAndFlush(u);
    }

    private Long createProduct(String sku, String barcode, String name, Long categoryId,
                               String price, int qty, Long warehouseId) {
        CreateProductRequest req = new CreateProductRequest();
        req.setSku(sku);
        req.setBarcode(barcode);
        req.setName(name);
        req.setCategoryId(categoryId);
        req.setSellingPrice(new BigDecimal(price));
        req.setPurchasePrice(new BigDecimal("10.00"));
        req.setInitialQuantity(qty);
        req.setWarehouseId(warehouseId);
        return productService.createProduct(req).getId();
    }

    private CreateSaleOrderRequest saleRequest(Long productId, int qty, BigDecimal unitPrice,
                                               String method, BigDecimal amountReceived) {
        CreateSaleOrderItem item = new CreateSaleOrderItem();
        item.setProductId(productId);
        item.setQuantity(qty);
        item.setUnitPrice(unitPrice);
        CreateSaleOrderRequest req = new CreateSaleOrderRequest();
        req.setItems(List.of(item));
        req.setPaymentMethod(method);
        req.setPaymentStatus("PAID");
        req.setAmountReceived(amountReceived);
        req.setIdempotencyKey("pos-e2e-" + UUID.randomUUID());
        return req;
    }

    private <T> T inNewTenant(String tenantId, Supplier<T> work) {
        return TenantContext.callAs(tenantId, () -> {
            TransactionTemplate tx = new TransactionTemplate(transactionManager);
            tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            return tx.execute(status -> work.get());
        });
    }
}
