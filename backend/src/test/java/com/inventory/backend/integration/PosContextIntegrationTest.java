package com.inventory.backend.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inventory.backend.base.BaseIntegrationTest;
import com.inventory.backend.dto.CreateSaleOrderItem;
import com.inventory.backend.dto.CreateSaleOrderRequest;
import com.inventory.backend.exception.BusinessRuleViolationException;
import com.inventory.backend.model.Branch;
import com.inventory.backend.model.Role;
import com.inventory.backend.model.SaleOrder;
import com.inventory.backend.model.User;
import com.inventory.backend.model.UserStatus;
import com.inventory.backend.model.Warehouse;
import com.inventory.backend.repository.BranchRepository;
import com.inventory.backend.repository.JournalEntryRepository;
import com.inventory.backend.repository.RoleRepository;
import com.inventory.backend.repository.SaleOrderRepository;
import com.inventory.backend.repository.UserRepository;
import com.inventory.backend.repository.WarehouseRepository;
import com.inventory.backend.security.RolePermissionCatalog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * POS context is owned by the backend: organization, assigned branch and that
 * branch's configured default selling warehouse all come from the authenticated
 * security context, never from the browser.
 */
class PosContextIntegrationTest extends BaseIntegrationTest {

    private static final String PASSWORD = "PosContext#2026-Secure";

    @Autowired private BranchRepository branchRepository;
    @Autowired private WarehouseRepository warehouseRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private SaleOrderRepository saleOrderRepository;
    @Autowired private JournalEntryRepository journalEntryRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private ObjectMapper json;
    @Autowired private com.inventory.backend.service.ProductService productService;
    @Autowired private com.inventory.backend.repository.CategoryRepository categoryRepository;

    private String adminToken;
    private Branch defaultBranch;

    @BeforeEach
    void seed() throws Exception {
        adminToken = loginAsSuperAdmin();
        defaultBranch = branchRepository.findById("default-main").orElseThrow();
    }

    @Test
    @DisplayName("the authenticated cashier gets their resolved branch and default selling warehouse")
    void posContextIsResolvedFromSecurityContext() throws Exception {
        var body = json.readTree(mockMvc.perform(get("/api/v1/sales/pos-context")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .path("data");

        assertEquals("default-main", body.path("branch").path("id").asText());
        assertEquals(defaultBranch.getName(), body.path("branch").path("name").asText());
        assertTrue(body.path("warehouse").path("name").asText().length() > 0);
        assertEquals("default", body.path("organization").path("id").asText());
        assertTrue(body.path("cashier").has("name"));
        assertTrue(body.path("canSell").asBoolean());
        assertEquals("ETB", body.path("currency").asText());
        assertFalse(body.toString().contains("password"), "no secret may be returned");
    }

    @Test
    @DisplayName("a branch without a configured default selling warehouse is a clear 409")
    void missingDefaultSellingWarehouseIsRefused() throws Exception {
        Warehouse configured = defaultBranch.getDefaultSellingWarehouse();
        defaultBranch.setDefaultSellingWarehouse(null);
        branchRepository.saveAndFlush(defaultBranch);

        try {
            var response = mockMvc.perform(get("/api/v1/sales/pos-context")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isConflict()).andReturn()
                    .getResponse().getContentAsString();
            var body = json.readTree(response);
            assertEquals("NO_DEFAULT_SELLING_WAREHOUSE", body.path("code").asText());
            assertTrue(body.path("message").asText().contains("administrator"));
        } finally {
            defaultBranch.setDefaultSellingWarehouse(configured);
            branchRepository.saveAndFlush(defaultBranch);
        }
    }

    @Test
    @DisplayName("a sale persists the backend-resolved branch and warehouse and posts a balanced journal")
    void salePersistsResolvedContextAndAccounting() throws Exception {
        CategoryAndProduct product = createProduct();
        CreateSaleOrderItem item = new CreateSaleOrderItem();
        item.setProductId(product.productId());
        item.setQuantity(2);
        item.setUnitPrice(new BigDecimal("100.00"));

        CreateSaleOrderRequest request = new CreateSaleOrderRequest();
        request.setItems(List.of(item));
        request.setPaymentMethod("CASH");
        request.setPaymentStatus("PAID");
        request.setIdempotencyKey(UUID.randomUUID().toString());

        var response = mockMvc.perform(post("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(request)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        var data = json.readTree(response).path("data");

        assertEquals(defaultBranch.getId(), data.path("branchId").asText());
        assertEquals(defaultBranch.getName(), data.path("branchName").asText());
        assertEquals("default", data.path("organizationId").asText());
        assertTrue(data.path("warehouseName").asText().length() > 0);
        assertTrue(data.path("cashier").has("name"));
        assertTrue(data.path("walkIn").asBoolean(), "POS sales use the defined walk-in customer");

        SaleOrder stored = saleOrderRepository.findById(data.path("id").asLong()).orElseThrow();
        assertNotNull(stored.getBranch());
        assertNotNull(stored.getWarehouse());
        assertNotNull(stored.getCustomer());
        assertEquals("WALK-IN", stored.getCustomer().getCustomerNumber());

        var journal = journalEntryRepository.findBySourceTypeAndSourceId("SALE", String.valueOf(stored.getId())).stream().findFirst();
        assertTrue(journal.isPresent(), "a successful sale must post a journal");
        assertEquals(0, journal.get().getTotalDebit().compareTo(journal.get().getTotalCredit()),
                "the journal must balance");
    }

    @Test
    @DisplayName("sale VAT is calculated from the server tax rule and client overrides are rejected")
    void saleTaxIsCalculatedFromResolvedContext() throws Exception {
        CategoryAndProduct product = createProduct();
        BigDecimal subtotal = new BigDecimal("200.00");
        BigDecimal taxRate = new BigDecimal(json.readTree(mockMvc.perform(get("/api/v1/sales/pos-context")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .path("data").path("taxRate").asText());
        BigDecimal expectedTax = subtotal.multiply(taxRate).setScale(2, RoundingMode.HALF_UP);

        CreateSaleOrderRequest request = new CreateSaleOrderRequest();
        request.setItems(List.of(saleItem(product.productId(), 2)));
        request.setPaymentMethod("CASH");
        request.setPaymentStatus("PAID");
        request.setIdempotencyKey(UUID.randomUUID().toString());

        var response = json.readTree(mockMvc.perform(post("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(request)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString())
                .path("data");
        assertEquals(0, expectedTax.compareTo(new BigDecimal(response.path("tax").asText())));
        assertEquals(0, subtotal.add(expectedTax).compareTo(new BigDecimal(response.path("finalAmount").asText())));

        request.setTax(expectedTax.add(BigDecimal.ONE));
        request.setIdempotencyKey(UUID.randomUUID().toString());
        var rejected = json.readTree(mockMvc.perform(post("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(request)))
                .andExpect(status().isConflict()).andReturn().getResponse().getContentAsString());
        assertEquals("POS_TAX_MISMATCH", rejected.path("code").asText());
    }

    private CreateSaleOrderItem saleItem(Long productId, int quantity) {
        CreateSaleOrderItem item = new CreateSaleOrderItem();
        item.setProductId(productId);
        item.setQuantity(quantity);
        item.setUnitPrice(new BigDecimal("100.00"));
        return item;
    }

    @Test
    @DisplayName("a caller-supplied warehouse that disagrees with the resolved one is rejected")
    void mismatchedWarehouseIsRejected() throws Exception {
        CategoryAndProduct product = createProduct();
        CreateSaleOrderItem item = new CreateSaleOrderItem();
        item.setProductId(product.productId());
        item.setQuantity(1);
        item.setUnitPrice(new BigDecimal("100.00"));

        CreateSaleOrderRequest request = new CreateSaleOrderRequest();
        request.setItems(List.of(item));
        request.setWarehouseId(999999L);
        request.setPaymentMethod("CASH");
        request.setPaymentStatus("PAID");
        request.setIdempotencyKey(UUID.randomUUID().toString());

        mockMvc.perform(post("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(request)))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("GET /products?warehouseId=... returns warehouse-specific stock instead of aggregate stock")
    void productListScopedToWarehouseStock() throws Exception {
        CategoryAndProduct product = createProduct();
        Warehouse secondary = warehouseRepository.saveAndFlush(Warehouse.builder()
                .name("Secondary Empty Warehouse")
                .location("Branch B")
                .branch(defaultBranch)
                .active(true)
                .sellingEnabled(true)
                .isDeleted(false)
                .build());

        Long defaultWhId = defaultBranch.getDefaultSellingWarehouse().getId();

        var defaultWhBody = json.readTree(mockMvc.perform(get("/api/v1/products")
                        .param("warehouseId", String.valueOf(defaultWhId))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());

        var secondaryWhBody = json.readTree(mockMvc.perform(get("/api/v1/products")
                        .param("warehouseId", String.valueOf(secondary.getId()))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());

        int qtyInDefault = extractProductQuantity(defaultWhBody, product.productId());
        int qtyInSecondary = extractProductQuantity(secondaryWhBody, product.productId());

        assertEquals(50, qtyInDefault);
        assertEquals(0, qtyInSecondary);
    }

    @Test
    @DisplayName("administrator can configure branch default selling warehouse via REST API")
    void adminCanConfigureDefaultSellingWarehouse() throws Exception {
        Warehouse secondary = warehouseRepository.saveAndFlush(Warehouse.builder()
                .name("Configure Target Warehouse")
                .location("Zone 2")
                .branch(defaultBranch)
                .active(true)
                .sellingEnabled(true)
                .isDeleted(false)
                .build());

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .put("/api/v1/organizations/branches/{branchId}/default-selling-warehouse", "default-main")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(java.util.Map.of("warehouseId", secondary.getId()))))
                .andExpect(status().isOk());

        var body = json.readTree(mockMvc.perform(get("/api/v1/sales/pos-context")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .path("data");
        assertEquals(secondary.getId().longValue(), body.path("warehouse").path("id").asLong());
    }

    private int extractProductQuantity(com.fasterxml.jackson.databind.JsonNode root, Long productId) {
        var content = root.path("data").path("content");
        for (var node : content) {
            if (node.path("id").asLong() == productId) {
                return node.path("quantity").asInt();
            }
        }
        fail("Expected product " + productId + " in response: " + root);
        return -1;
    }

    private CategoryAndProduct createProduct() throws Exception {
        com.inventory.backend.dto.CreateProductRequest p = new com.inventory.backend.dto.CreateProductRequest();
        p.setSku("POSC-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        p.setName("POS context product");
        p.setCategoryId(categoryRepository.findAll().stream().findFirst().orElseThrow().getId());
        p.setSellingPrice(new BigDecimal("100.00"));
        p.setPurchasePrice(new BigDecimal("60.00"));
        p.setInitialQuantity(50);
        return new CategoryAndProduct(productService.createProduct(p).getId());
    }

    private record CategoryAndProduct(Long productId) {
    }
}
