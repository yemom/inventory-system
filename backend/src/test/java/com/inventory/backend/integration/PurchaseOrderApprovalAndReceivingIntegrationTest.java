package com.inventory.backend.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inventory.backend.base.BaseIntegrationTest;
import com.inventory.backend.dto.CreateProductRequest;
import com.inventory.backend.dto.CreatePurchaseOrderItem;
import com.inventory.backend.dto.CreatePurchaseOrderRequest;
import com.inventory.backend.model.Branch;
import com.inventory.backend.model.Category;
import com.inventory.backend.model.Organization;
import com.inventory.backend.model.PurchaseOrder;
import com.inventory.backend.model.Role;
import com.inventory.backend.model.StockMovement;
import com.inventory.backend.model.Supplier;
import com.inventory.backend.model.User;
import com.inventory.backend.model.UserStatus;
import com.inventory.backend.model.Warehouse;
import com.inventory.backend.repository.CategoryRepository;
import com.inventory.backend.repository.JournalEntryRepository;
import com.inventory.backend.repository.OrganizationRepository;
import com.inventory.backend.repository.ProductRepository;
import com.inventory.backend.repository.PurchaseOrderRepository;
import com.inventory.backend.repository.RoleRepository;
import com.inventory.backend.repository.StockMovementRepository;
import com.inventory.backend.repository.SupplierRepository;
import com.inventory.backend.repository.UserRepository;
import com.inventory.backend.repository.WarehouseRepository;
import com.inventory.backend.repository.WarehouseStockRepository;
import com.inventory.backend.service.ProductService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end verification of Purchase Order approval, maker-checker separation,
 * full & partial receiving validation, cancelled/rejected guards, RBAC, and
 * duplicate submission protection.
 */
class PurchaseOrderApprovalAndReceivingIntegrationTest extends BaseIntegrationTest {

    private static final String STAFF_PASS = "PoAudit#2026-Strong";

    @Autowired private ProductService productService;
    @Autowired private ProductRepository productRepository;
    @Autowired private PurchaseOrderRepository purchaseOrderRepository;
    @Autowired private StockMovementRepository stockMovementRepository;
    @Autowired private WarehouseStockRepository warehouseStockRepository;
    @Autowired private WarehouseRepository warehouseRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private SupplierRepository supplierRepository;
    @Autowired private JournalEntryRepository journalEntryRepository;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private ObjectMapper json;

    private String adminToken;
    private String manager1Token;
    private String manager2Token;
    private String inventoryStaffToken;
    private String cashierToken;
    private Long warehouseId;
    private Long productId;
    private Long supplierId;
    private Branch mainBranch;

    @BeforeEach
    void seed() throws Exception {
        adminToken = loginAsSuperAdmin();
        Warehouse wh = warehouseRepository.findAll().stream().findFirst().orElseThrow();
        warehouseId = wh.getId();
        mainBranch = wh.getBranch();

        Long categoryId = categoryRepository.findAll().stream().findFirst()
                .orElseGet(() -> categoryRepository.save(Category.builder().name("PO Audit Cat").build()))
                .getId();

        CreateProductRequest prodReq = new CreateProductRequest();
        prodReq.setSku("POAUD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        prodReq.setName("PO Audit Item");
        prodReq.setCategoryId(categoryId);
        prodReq.setPurchasePrice(new BigDecimal("50.00"));
        prodReq.setSellingPrice(new BigDecimal("100.00"));
        prodReq.setInitialQuantity(0);
        prodReq.setWarehouseId(warehouseId);
        productId = productService.createProduct(prodReq).getId();

        Supplier sup = supplierRepository.saveAndFlush(Supplier.builder()
                .supplierNumber("SUP-AUD-" + UUID.randomUUID().toString().substring(0, 6))
                .companyName("Audit Supplier Co.")
                .build());
        supplierId = sup.getId();

        String suffix = UUID.randomUUID().toString().substring(0, 6);
        User m1 = createStaffUser("po_mgr1_" + suffix, "MANAGER");
        User m2 = createStaffUser("po_mgr2_" + suffix, "MANAGER");
        User inv = createStaffUser("po_inv_" + suffix, "INVENTORY_STAFF");
        User cash = createStaffUser("po_cash_" + suffix, "CASHIER");

        manager1Token = login(m1.getEmail(), STAFF_PASS);
        manager2Token = login(m2.getEmail(), STAFF_PASS);
        inventoryStaffToken = login(inv.getEmail(), STAFF_PASS);
        cashierToken = login(cash.getEmail(), STAFF_PASS);
    }

    private User createStaffUser(String username, String roleName) {
        Role role = roleRepository.findByName(roleName).orElseThrow();
        return userRepository.saveAndFlush(User.builder()
                .username(username)
                .firstName("Test")
                .lastName(roleName)
                .email(username + "@stockflow.local")
                .passwordHash(passwordEncoder.encode(STAFF_PASS))
                .role(role)
                .branchEntity(mainBranch)
                .branch(mainBranch != null ? mainBranch.getName() : null)
                .status(UserStatus.ACTIVE)
                .isDeleted(false)
                .build());
    }

    private PurchaseOrder createOrder(String actorToken, int qty) throws Exception {
        CreatePurchaseOrderItem item = new CreatePurchaseOrderItem();
        item.setProductId(productId);
        item.setQuantity(qty);
        item.setUnitCost(new BigDecimal("50.00"));

        CreatePurchaseOrderRequest req = new CreatePurchaseOrderRequest();
        req.setSupplierId(supplierId);
        req.setSupplierName("Audit Supplier Co.");
        req.setWarehouseId(warehouseId);
        req.setItems(List.of(item));

        MvcResult res = mockMvc.perform(post("/api/v1/purchases")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + actorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();

        long id = json.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
        return purchaseOrderRepository.findById(id).orElseThrow();
    }

    private int stockOnHand() {
        return warehouseStockRepository.findByProductIdAndWarehouseId(productId, warehouseId)
                .map(ws -> ws.getQuantity()).orElse(0);
    }

    @Test
    @DisplayName("1 & 2. Draft and Pending-Approval POs cannot be received (full or partial)")
    void draftAndPendingApprovalOrdersCannotBeReceived() throws Exception {
        PurchaseOrder draft = createOrder(manager1Token, 10);
        assertEquals(PurchaseOrder.STATUS_DRAFT, draft.getStatus());
        long lineId = draft.getItems().get(0).getId();

        // Manager cannot skip approval and call full receive
        mockMvc.perform(post("/api/v1/purchases/" + draft.getId() + "/receive")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + manager2Token))
                .andExpect(status().isBadRequest());

        // Nor partial receive
        mockMvc.perform(post("/api/v1/purchases/" + draft.getId() + "/receive-partial")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + manager2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"" + lineId + "\":4}"))
                .andExpect(status().isBadRequest());

        // PENDING_APPROVAL is likewise blocked from both full and partial receiving
        draft.setStatus(PurchaseOrder.STATUS_PENDING_APPROVAL);
        purchaseOrderRepository.saveAndFlush(draft);

        mockMvc.perform(post("/api/v1/purchases/" + draft.getId() + "/receive")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + manager2Token))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/purchases/" + draft.getId() + "/receive-partial")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + manager2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"" + lineId + "\":4}"))
                .andExpect(status().isBadRequest());

        assertEquals(0, stockOnHand());
        assertEquals(0, productRepository.findById(productId).orElseThrow().getQuantity());
        assertFalse(journalEntryRepository.existsBySourceTypeAndSourceIdAndStatus("PURCHASE", String.valueOf(draft.getId()), "POSTED"));
    }

    @Test
    @DisplayName("3. Maker cannot self-approve own PO; strict mode enforces separation even on Super Admin")
    void makerCannotSelfApprove() throws Exception {
        PurchaseOrder draft = createOrder(manager1Token, 10);

        mockMvc.perform(post("/api/v1/purchases/" + draft.getId() + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + manager1Token))
                .andExpect(status().isForbidden());

        // Even strict maker-checker on Super Admin forces DRAFT and blocks self-approval
        Organization org = organizationRepository.findById("default").orElseThrow();
        org.setStrictMakerChecker(true);
        organizationRepository.saveAndFlush(org);
        try {
            PurchaseOrder strictDraft = createOrder(adminToken, 5);
            assertEquals(PurchaseOrder.STATUS_DRAFT, strictDraft.getStatus());

            mockMvc.perform(post("/api/v1/purchases/" + strictDraft.getId() + "/approve")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isForbidden());
        } finally {
            org.setStrictMakerChecker(false);
            organizationRepository.saveAndFlush(org);
        }
    }

    @Test
    @DisplayName("4 & 5. Approved PO can be received by authorized checker/receiver, unauthorized user rejected")
    void approvedOrderReceivingAndRbac() throws Exception {
        PurchaseOrder order = createOrder(manager1Token, 12);

        // Second manager independently approves
        mockMvc.perform(post("/api/v1/purchases/" + order.getId() + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + manager2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"Checked & approved\"}"))
                .andExpect(status().isOk());

        PurchaseOrder approved = purchaseOrderRepository.findById(order.getId()).orElseThrow();
        assertEquals(PurchaseOrder.STATUS_ORDERED, approved.getStatus());
        assertNotNull(approved.getApprovedBy());
        assertNotNull(approved.getApprovedAt());

        // Cashier lacks PURCHASE_APPROVE / INVENTORY_RECEIVE -> 403
        mockMvc.perform(post("/api/v1/purchases/" + order.getId() + "/receive")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cashierToken))
                .andExpect(status().isForbidden());
        assertEquals(0, stockOnHand());

        // Authorized INVENTORY_STAFF receives the approved PO
        mockMvc.perform(post("/api/v1/purchases/" + order.getId() + "/receive")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + inventoryStaffToken))
                .andExpect(status().isOk());

        PurchaseOrder received = purchaseOrderRepository.findById(order.getId()).orElseThrow();
        assertEquals(PurchaseOrder.STATUS_RECEIVED, received.getStatus());
        assertEquals(12, stockOnHand());
        assertNotNull(received.getReceivedBy());
        assertNotNull(received.getReceivedAt());
        assertEquals(approved.getApprovedBy().getId(), received.getApprovedBy().getId(),
                "Receiving must not overwrite original approver");
        assertTrue(journalEntryRepository.existsBySourceTypeAndSourceIdAndStatus(
                "PURCHASE", String.valueOf(order.getId()), "POSTED"));
    }

    @Test
    @DisplayName("6 & 7. Cancelled PO cannot be received via full or partial endpoint")
    void cancelledOrderCannotBeFullyOrPartiallyReceived() throws Exception {
        PurchaseOrder order = createOrder(manager1Token, 10);
        mockMvc.perform(post("/api/v1/purchases/" + order.getId() + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + manager2Token))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/purchases/" + order.getId() + "/cancel")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + manager2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Supplier out of stock\"}"))
                .andExpect(status().isOk());

        long lineId = order.getItems().get(0).getId();

        mockMvc.perform(post("/api/v1/purchases/" + order.getId() + "/receive")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + manager2Token))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/purchases/" + order.getId() + "/receive-partial")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + manager2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"" + lineId + "\":5}"))
                .andExpect(status().isBadRequest());

        assertEquals(0, stockOnHand());
        assertEquals(0, supplierRepository.findById(supplierId).orElseThrow()
                .getOutstandingBalance().compareTo(BigDecimal.ZERO));
    }

    @Test
    @DisplayName("8. Rejected PO cannot be received (full or partial)")
    void rejectedOrderCannotBeReceived() throws Exception {
        PurchaseOrder order = createOrder(manager1Token, 8);
        mockMvc.perform(post("/api/v1/purchases/" + order.getId() + "/reject")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + manager2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Overpriced quote\"}"))
                .andExpect(status().isOk());

        PurchaseOrder rejected = purchaseOrderRepository.findById(order.getId()).orElseThrow();
        assertEquals(PurchaseOrder.STATUS_REJECTED, rejected.getStatus());
        long lineId = rejected.getItems().get(0).getId();

        mockMvc.perform(post("/api/v1/purchases/" + order.getId() + "/receive")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + manager2Token))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/purchases/" + order.getId() + "/receive-partial")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + manager2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"" + lineId + "\":3}"))
                .andExpect(status().isBadRequest());

        assertEquals(0, stockOnHand());
    }

    @Test
    @DisplayName("9, 10, 11 & 12. Partial receiving bounds, unknown line rejection, and idempotent retry")
    void partialReceivingValidationAndIdempotency() throws Exception {
        PurchaseOrder order = createOrder(manager1Token, 10);
        mockMvc.perform(post("/api/v1/purchases/" + order.getId() + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + manager2Token))
                .andExpect(status().isOk());
        long lineId = order.getItems().get(0).getId();

        // Unknown line ID is rejected
        mockMvc.perform(post("/api/v1/purchases/" + order.getId() + "/receive-partial")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + inventoryStaffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"999999\":2}"))
                .andExpect(status().isBadRequest());

        // Non-positive quantity rejected
        mockMvc.perform(post("/api/v1/purchases/" + order.getId() + "/receive-partial")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + inventoryStaffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"" + lineId + "\":0}"))
                .andExpect(status().isBadRequest());

        // Idempotent partial receipt of 4 units submitted twice with same key -> only +4 stock!
        String idemKey = "po-part-" + UUID.randomUUID();
        mockMvc.perform(post("/api/v1/purchases/" + order.getId() + "/receive-partial")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + inventoryStaffToken)
                        .header("X-Idempotency-Key", idemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"" + lineId + "\":4}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/purchases/" + order.getId() + "/receive-partial")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + inventoryStaffToken)
                        .header("X-Idempotency-Key", idemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"" + lineId + "\":4}"))
                .andExpect(status().isOk());

        assertEquals(4, stockOnHand());
        assertEquals(1, stockMovementRepository.findByProductId(productId, org.springframework.data.domain.Pageable.unpaged())
                .stream().filter(m -> StockMovement.TYPE_PURCHASE_RECEIPT.equals(m.getType())).count());

        // Over-receiving remaining (7 > 6 outstanding) is rejected cleanly without partial updates
        mockMvc.perform(post("/api/v1/purchases/" + order.getId() + "/receive-partial")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + inventoryStaffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"" + lineId + "\":7}"))
                .andExpect(status().isBadRequest());
        assertEquals(4, stockOnHand());

        // Finish remaining 6 via full receive -> transitions to RECEIVED
        mockMvc.perform(post("/api/v1/purchases/" + order.getId() + "/receive")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + inventoryStaffToken))
                .andExpect(status().isOk());
        assertEquals(10, stockOnHand());
        assertEquals(PurchaseOrder.STATUS_RECEIVED,
                purchaseOrderRepository.findById(order.getId()).orElseThrow().getStatus());
    }
}
