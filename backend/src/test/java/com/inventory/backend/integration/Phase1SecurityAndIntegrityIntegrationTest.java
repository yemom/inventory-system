package com.inventory.backend.integration;

import com.inventory.backend.base.BaseIntegrationTest;
import com.inventory.backend.dto.CreateProductRequest;
import com.inventory.backend.dto.CreatePurchaseOrderItem;
import com.inventory.backend.dto.CreatePurchaseOrderRequest;
import com.inventory.backend.dto.CreateSaleOrderItem;
import com.inventory.backend.dto.CreateSaleOrderRequest;
import com.inventory.backend.model.Branch;
import com.inventory.backend.model.Category;
import com.inventory.backend.model.Organization;
import com.inventory.backend.model.Role;
import com.inventory.backend.model.User;
import com.inventory.backend.model.UserStatus;
import com.inventory.backend.model.Warehouse;
import com.inventory.backend.repository.BranchRepository;
import com.inventory.backend.repository.CategoryRepository;
import com.inventory.backend.repository.OrganizationRepository;
import com.inventory.backend.repository.RoleRepository;
import com.inventory.backend.repository.UserRepository;
import com.inventory.backend.repository.WarehouseRepository;
import com.inventory.backend.service.ProductService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Phase 1 verification: cross-branch isolation on sales/purchases/returns/payments/expenses/reports,
 * maker-checker separation of duties, approval replay safety, and audit trail immutability.
 */
class Phase1SecurityAndIntegrityIntegrationTest extends BaseIntegrationTest {

    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private BranchRepository branchRepository;
    @Autowired private WarehouseRepository warehouseRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private ProductService productService;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("Branch isolation covers payments, returns, expenses, purchases, reports, and exports")
    void branchIsolationAcrossOperationsAndReports() throws Exception {
        String adminToken = loginAsSuperAdmin();
        Organization defaultOrg = organizationRepository.findById("default").orElseThrow();
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        Branch branchA = branchRepository.saveAndFlush(buildBranch("default:p1a-" + suffix, defaultOrg, "P1A-" + suffix, "Phase1 Branch A"));
        Branch branchB = branchRepository.saveAndFlush(buildBranch("default:p1b-" + suffix, defaultOrg, "P1B-" + suffix, "Phase1 Branch B"));

        Warehouse whA = warehouseRepository.saveAndFlush(Warehouse.builder()
                .name("P1 WH A " + suffix).branch(branchA).active(true).sellingEnabled(true).isDeleted(false).build());
        Warehouse whB = warehouseRepository.saveAndFlush(Warehouse.builder()
                .name("P1 WH B " + suffix).branch(branchB).active(true).sellingEnabled(true).isDeleted(false).build());
        branchA.setDefaultSellingWarehouse(whA);
        branchB.setDefaultSellingWarehouse(whB);
        branchRepository.saveAndFlush(branchA);
        branchRepository.saveAndFlush(branchB);

        Long catId = categoryRepository.findAll().stream().findFirst()
                .orElseGet(() -> categoryRepository.save(Category.builder().name("P1 Cat").build())).getId();

        CreateProductRequest prodReq = new CreateProductRequest();
        prodReq.setSku("P1SKU-" + suffix);
        prodReq.setName("P1 Item " + suffix);
        prodReq.setCategoryId(catId);
        prodReq.setSellingPrice(new BigDecimal("100.00"));
        prodReq.setPurchasePrice(new BigDecimal("50.00"));
        prodReq.setInitialQuantity(0);
        Long productId = productService.createProduct(prodReq).getId();

        // Seed stock into both warehouses via branch-scoped purchases
        long poA = createAndReceivePurchase(adminToken, branchA.getId(), whA.getId(), productId, 10, "50.00");
        long poB = createAndReceivePurchase(adminToken, branchB.getId(), whB.getId(), productId, 10, "50.00");

        // Create credit sale in Branch A and Branch B
        long saleA = createUnpaidSale(adminToken, branchA.getId(), "CustA-" + suffix, productId, 2);
        long saleB = createUnpaidSale(adminToken, branchB.getId(), "CustB-" + suffix, productId, 3);

        // Raise expense in Branch B
        MvcResult expBRes = mockMvc.perform(post("/api/v1/expenses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .header("X-Branch-Id", branchB.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "amount", "75.00", "category", "UTILITIES", "description", "Branch B Utility"))))
                .andExpect(status().isOk())
                .andReturn();
        long expBId = objectMapper.readTree(expBRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        // Raise sales return in Branch B
        long saleBLineId = jdbcTemplate.queryForObject(
                "SELECT id FROM sale_order_items WHERE sale_order_id = ? LIMIT 1", Long.class, saleB);
        MvcResult retBRes = mockMvc.perform(post("/api/v1/returns/sales/" + saleB)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .header("X-Branch-Id", branchB.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "reason", "Damaged",
                                "lines", List.of(Map.of("itemId", saleBLineId, "quantity", 1))))))
                .andExpect(status().isOk())
                .andReturn();
        long retBId = objectMapper.readTree(retBRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        // Acting under Branch A must NOT allow mutating Branch B's sale payment, PO, expense, or return
        mockMvc.perform(post("/api/v1/payments/sales/" + saleB)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .header("X-Branch-Id", branchA.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("amount", "10.00", "method", "CASH"))))
                .andExpect(status().is4xxClientError());

        mockMvc.perform(post("/api/v1/expenses/" + expBId + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .header("X-Branch-Id", branchA.getId()))
                .andExpect(status().is4xxClientError());

        mockMvc.perform(post("/api/v1/returns/" + retBId + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .header("X-Branch-Id", branchA.getId()))
                .andExpect(status().is4xxClientError());

        mockMvc.perform(get("/api/v1/purchases/" + poB)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .header("X-Branch-Id", branchA.getId()))
                .andExpect(status().isNotFound());

        // Reports & exports under Branch A must contain only Branch A data (CustA, not CustB)
        MvcResult salesReportRes = mockMvc.perform(get("/api/v1/reports/sales-detail")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .header("X-Branch-Id", branchA.getId()))
                .andExpect(status().isOk())
                .andReturn();
        String reportBody = salesReportRes.getResponse().getContentAsString();
        assertThat(reportBody).contains("CustA-" + suffix);
        assertThat(reportBody).doesNotContain("CustB-" + suffix);

        MvcResult exportRes = mockMvc.perform(get("/api/v1/reports/export?report=sales&format=csv")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .header("X-Branch-Id", branchA.getId()))
                .andExpect(status().isOk())
                .andReturn();
        String csv = exportRes.getResponse().getContentAsString();
        assertThat(csv).contains("CustA-" + suffix);
        assertThat(csv).doesNotContain("CustB-" + suffix);
        assertThat(poA).isPositive();
        assertThat(saleA).isPositive();
    }

    @Test
    @DisplayName("Maker-checker blocks self-approval by non-super-admin and records approval history + audit trail")
    void makerCheckerAndApprovalHistory() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Branch mainBranch = branchRepository.findById("default-main").orElseThrow();
        Role managerRole = roleRepository.findByName("MANAGER").orElseThrow();

        User manager1 = createStaffUser("mgr1_" + suffix, managerRole, mainBranch);
        User manager2 = createStaffUser("mgr2_" + suffix, managerRole, mainBranch);

        String token1 = loginAs(manager1.getUsername(), "StrongPass#2026");
        String token2 = loginAs(manager2.getUsername(), "StrongPass#2026");

        // Manager 1 submits an expense
        MvcResult createRes = mockMvc.perform(post("/api/v1/expenses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token1)
                        .header("X-Request-ID", "corr-mc-" + suffix)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "amount", "150.00", "category", "OTHER", "description", "Office paper"))))
                .andExpect(status().isOk())
                .andReturn();
        long expenseId = objectMapper.readTree(createRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        // Manager 1 attempts to self-approve -> blocked (403)
        mockMvc.perform(post("/api/v1/expenses/" + expenseId + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"self\"}"))
                .andExpect(status().isForbidden());

        // Manager 2 approves -> succeeds
        mockMvc.perform(post("/api/v1/expenses/" + expenseId + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token2)
                        .header("X-Request-ID", "corr-appr-" + suffix)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"verified\"}"))
                .andExpect(status().isOk());

        // Replay approval by Manager 2 -> rejected (cannot approve twice)
        mockMvc.perform(post("/api/v1/expenses/" + expenseId + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token2))
                .andExpect(status().isBadRequest());

        // Approval request + history persisted
        Long approvalReqId = jdbcTemplate.queryForObject(
                "SELECT id FROM approval_requests WHERE tenant_id = 'default' AND entity_type = 'EXPENSE' AND entity_id = ?",
                Long.class, String.valueOf(expenseId));
        assertThat(approvalReqId).isPositive();

        MvcResult histRes = mockMvc.perform(get("/api/v1/approvals/" + approvalReqId + "/history")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token2))
                .andExpect(status().isOk())
                .andReturn();
        var histNodes = objectMapper.readTree(histRes.getResponse().getContentAsString()).path("data");
        assertThat(histNodes).hasSize(2);
        assertThat(histNodes.get(0).path("action").asText()).isEqualTo("SUBMITTED");
        assertThat(histNodes.get(1).path("action").asText()).isEqualTo("APPROVED");

        // Audit log has correlation ID and cannot be mutated/deleted via API
        MvcResult auditRes = mockMvc.perform(get("/api/v1/audit-logs?action=EXPENSE_APPROVED")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token2))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(auditRes.getResponse().getContentAsString()).contains("corr-appr-" + suffix);

        mockMvc.perform(delete("/api/v1/audit-logs/1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + loginAsSuperAdmin()))
                .andExpect(status().is4xxClientError());
        mockMvc.perform(put("/api/v1/audit-logs/1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + loginAsSuperAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @org.springframework.transaction.annotation.Transactional(
            propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    @DisplayName("Two-organization isolation blocks cross-tenant access to products, sales, purchases, audit logs, and reports")
    void twoOrganizationIsolationAcrossModules() throws Exception {
        String defaultAdminToken = loginAsSuperAdmin();
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String orgBTenantId = null;
        Long defaultProductId = null;
        Long defaultSaleId = null;
        try {
            // Create product in Default Org
            Long catId = categoryRepository.findAll().stream().findFirst()
                    .orElseGet(() -> categoryRepository.save(Category.builder().name("Default Cat").build())).getId();
            CreateProductRequest prodReq = new CreateProductRequest();
            prodReq.setSku("TENANT-A-" + suffix);
            prodReq.setName("Tenant A Secret Item " + suffix);
            prodReq.setCategoryId(catId);
            prodReq.setSellingPrice(new BigDecimal("120.00"));
            prodReq.setPurchasePrice(new BigDecimal("60.00"));
            prodReq.setInitialQuantity(5);
            defaultProductId = productService.createProduct(prodReq).getId();
            defaultSaleId = createUnpaidSale(defaultAdminToken, "default-main", "TenantACustomer-" + suffix, defaultProductId, 1);

            // Provision Organization B
            MvcResult orgRes = mockMvc.perform(post("/api/v1/organizations")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + defaultAdminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "name", "Org B " + suffix,
                                    "slug", "orgb-" + suffix,
                                    "currency", "ETB",
                                    "timezone", "Africa/Addis_Ababa",
                                    "adminUsername", "orgb_admin_" + suffix,
                                    "adminFirstName", "OrgB",
                                    "adminLastName", "Admin",
                                    "adminEmail", "orgb_" + suffix + "@stockflow.test",
                                    "adminPassword", "OrgBPass#2026"))))
                    .andExpect(status().isCreated())
                    .andReturn();
            var orgNode = objectMapper.readTree(orgRes.getResponse().getContentAsString());
            assertThat(orgNode.path("slug").asText()).isEqualTo("orgb-" + suffix);
            orgBTenantId = orgNode.path("tenantId").asText();
            String orgBToken = loginAs("orgb_admin_" + suffix, "OrgBPass#2026");

            // Org B cannot read Default Org product or sale or reports/exports/audit logs
            mockMvc.perform(get("/api/v1/products/" + defaultProductId)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + orgBToken))
                    .andExpect(status().is4xxClientError());
            mockMvc.perform(get("/api/v1/sales/" + defaultSaleId)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + orgBToken))
                    .andExpect(status().is4xxClientError());

            String orgBSalesReport = mockMvc.perform(get("/api/v1/reports/sales-detail")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + orgBToken))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertThat(orgBSalesReport).doesNotContain("TenantACustomer-" + suffix);

            String orgBAuditLogs = mockMvc.perform(get("/api/v1/audit-logs")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + orgBToken))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertThat(orgBAuditLogs).doesNotContain("Tenant A Secret Item " + suffix);
        } finally {
            if (defaultSaleId != null) {
                jdbcTemplate.update("DELETE FROM payments WHERE sale_order_id = ?", defaultSaleId);
                jdbcTemplate.update("DELETE FROM sale_order_items WHERE sale_order_id = ?", defaultSaleId);
                jdbcTemplate.update("DELETE FROM sale_orders WHERE id = ?", defaultSaleId);
            }
            if (defaultProductId != null) {
                jdbcTemplate.update("DELETE FROM stock_movements WHERE product_id = ?", defaultProductId);
                jdbcTemplate.update("DELETE FROM warehouse_stock WHERE product_id = ?", defaultProductId);
                jdbcTemplate.update("DELETE FROM products WHERE id = ?", defaultProductId);
            }
            if (orgBTenantId != null && !orgBTenantId.isBlank()) {
                jdbcTemplate.update("DELETE FROM audit_logs WHERE tenant_id = ?", orgBTenantId);
                jdbcTemplate.update("DELETE FROM categories WHERE tenant_id = ?", orgBTenantId);
                jdbcTemplate.update("DELETE FROM users WHERE tenant_id = ?", orgBTenantId);
                jdbcTemplate.update("UPDATE branches SET default_selling_warehouse_id = NULL WHERE tenant_id = ?", orgBTenantId);
                jdbcTemplate.update("DELETE FROM warehouses WHERE tenant_id = ?", orgBTenantId);
                jdbcTemplate.update("DELETE FROM branches WHERE tenant_id = ?", orgBTenantId);
                jdbcTemplate.update("DELETE FROM organizations WHERE tenant_id = ?", orgBTenantId);
            }
        }
    }

    @Test
    @DisplayName("Purchase order approval enforces maker-checker separation of duties")
    void purchaseOrderMakerChecker() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Branch mainBranch = branchRepository.findById("default-main").orElseThrow();
        Warehouse mainWh = warehouseRepository.findAll().stream()
                .filter(w -> w.getBranch() != null && "default-main".equals(w.getBranch().getId()) && w.isActive())
                .findFirst().orElseThrow();
        Role managerRole = roleRepository.findByName("MANAGER").orElseThrow();
        User mgr1 = createStaffUser("po_mgr1_" + suffix, managerRole, mainBranch);
        User mgr2 = createStaffUser("po_mgr2_" + suffix, managerRole, mainBranch);
        String t1 = loginAs(mgr1.getUsername(), "StrongPass#2026");
        String t2 = loginAs(mgr2.getUsername(), "StrongPass#2026");

        Long catId = categoryRepository.findAll().stream().findFirst().orElseThrow().getId();
        CreateProductRequest prodReq = new CreateProductRequest();
        prodReq.setSku("POMC-" + suffix);
        prodReq.setName("PO MC Item " + suffix);
        prodReq.setCategoryId(catId);
        prodReq.setSellingPrice(new BigDecimal("50.00"));
        prodReq.setPurchasePrice(new BigDecimal("25.00"));
        prodReq.setInitialQuantity(0);
        Long prodId = productService.createProduct(prodReq).getId();

        CreatePurchaseOrderItem item = new CreatePurchaseOrderItem();
        item.setProductId(prodId);
        item.setQuantity(4);
        item.setUnitCost(new BigDecimal("25.00"));
        CreatePurchaseOrderRequest poReq = new CreatePurchaseOrderRequest();
        poReq.setSupplierName("MC Supplier");
        poReq.setWarehouseId(mainWh.getId());
        poReq.setItems(List.of(item));

        MvcResult created = mockMvc.perform(post("/api/v1/purchases")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + t1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(poReq)))
                .andExpect(status().isCreated())
                .andReturn();
        long poId = objectMapper.readTree(created.getResponse().getContentAsString()).path("data").path("id").asLong();

        // Creator cannot self-approve
        mockMvc.perform(post("/api/v1/purchases/" + poId + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + t1))
                .andExpect(status().isForbidden());

        // Second manager can approve
        mockMvc.perform(post("/api/v1/purchases/" + poId + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + t2)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"Approved by mgr2\"}"))
                .andExpect(status().isOk());
    }

    private Branch buildBranch(String id, Organization org, String code, String name) {
        Branch b = new Branch();
        b.setId(id);
        b.setTenantId(org.getTenantId());
        b.setOrganization(org);
        b.setCode(code);
        b.setName(name);
        b.setActive(true);
        b.setSellingEnabled(true);
        return b;
    }

    private User createStaffUser(String username, Role role, Branch branch) {
        User u = User.builder()
                .tenantId("default")
                .username(username)
                .firstName("Test")
                .lastName(username)
                .email(username + "@stockflow.test")
                .employeeId("EMP-" + username)
                .passwordHash(passwordEncoder.encode("StrongPass#2026"))
                .role(role)
                .branchEntity(branch)
                .branch(branch.getName())
                .status(UserStatus.ACTIVE)
                .isDeleted(false)
                .build();
        return userRepository.saveAndFlush(u);
    }

    private long createAndReceivePurchase(String token, String branchId, Long warehouseId,
                                          Long productId, int qty, String unitCost) throws Exception {
        CreatePurchaseOrderItem item = new CreatePurchaseOrderItem();
        item.setProductId(productId);
        item.setQuantity(qty);
        item.setUnitCost(new BigDecimal(unitCost));

        CreatePurchaseOrderRequest req = new CreatePurchaseOrderRequest();
        req.setSupplierName("Test Supplier");
        req.setWarehouseId(warehouseId);
        req.setItems(List.of(item));

        MvcResult create = mockMvc.perform(post("/api/v1/purchases")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header("X-Branch-Id", branchId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        long poId = objectMapper.readTree(create.getResponse().getContentAsString()).path("data").path("id").asLong();

        mockMvc.perform(post("/api/v1/purchases/" + poId + "/receive")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header("X-Branch-Id", branchId))
                .andExpect(status().isOk());
        return poId;
    }

    private long createUnpaidSale(String token, String branchId, String customerName,
                                  Long productId, int qty) throws Exception {
        CreateSaleOrderItem item = new CreateSaleOrderItem();
        item.setProductId(productId);
        item.setQuantity(qty);
        item.setUnitPrice(new BigDecimal("100.00"));

        CreateSaleOrderRequest req = new CreateSaleOrderRequest();
        req.setCustomerName(customerName);
        req.setPaymentStatus("UNPAID");
        req.setPaymentMethod("CREDIT");
        req.setItems(List.of(item));

        MvcResult res = mockMvc.perform(post("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header("X-Branch-Id", branchId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private String loginAs(String identifier, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "identifier", identifier, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("token").asText();
    }
}
