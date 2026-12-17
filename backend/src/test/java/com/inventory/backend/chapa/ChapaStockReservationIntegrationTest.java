package com.inventory.backend.chapa;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.inventory.backend.base.BaseIntegrationTest;
import com.inventory.backend.dto.CreateProductRequest;
import com.inventory.backend.dto.CreateSaleOrderItem;
import com.inventory.backend.dto.CreateSaleOrderRequest;
import com.inventory.backend.dto.ProductDTO;
import com.inventory.backend.dto.SaleOrderDTO;
import com.inventory.backend.model.Branch;
import com.inventory.backend.model.Category;
import com.inventory.backend.model.Organization;
import com.inventory.backend.model.Payment;
import com.inventory.backend.model.Product;
import com.inventory.backend.model.Role;
import com.inventory.backend.model.SaleOrder;
import com.inventory.backend.model.StockMovement;
import com.inventory.backend.model.StockReservation;
import com.inventory.backend.model.User;
import com.inventory.backend.model.UserStatus;
import com.inventory.backend.model.Warehouse;
import com.inventory.backend.repository.BranchRepository;
import com.inventory.backend.repository.CategoryRepository;
import com.inventory.backend.repository.JournalEntryRepository;
import com.inventory.backend.repository.OrganizationRepository;
import com.inventory.backend.repository.PaymentRepository;
import com.inventory.backend.repository.ProductRepository;
import com.inventory.backend.repository.RoleRepository;
import com.inventory.backend.repository.SaleOrderRepository;
import com.inventory.backend.repository.StockMovementRepository;
import com.inventory.backend.repository.StockReservationRepository;
import com.inventory.backend.repository.UserRepository;
import com.inventory.backend.repository.WarehouseRepository;
import com.inventory.backend.repository.WarehouseStockRepository;
import com.inventory.backend.service.ProductService;
import com.inventory.backend.service.WarehouseStockService;
import com.inventory.backend.tenant.TenantContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end integration tests (real PostgreSQL) proving temporary stock
 * reservation integrity across POS sale creation, Chapa checkout
 * initialization, webhook/verify settlement, expiration, cancellation,
 * concurrency, cross-tenant security, and late payment recovery.
 */
@SpringBootTest(properties = {
        "chapa.enabled=true",
        "chapa.mode=sandbox",
        "chapa.secret-key=CHASECK_TEST-fake-not-real",
        "chapa.base-url=https://api.chapa.co/v1",
        "chapa.callback-url=http://localhost:8081/api/v1/payments/chapa/callback",
        "chapa.return-url=http://localhost:3000/payments/chapa/return",
        "chapa.webhook-secret=test-webhook-secret",
        "chapa.stock-reservation-minutes=15"
})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ChapaStockReservationIntegrationTest extends BaseIntegrationTest {

    private static final String WEBHOOK_SECRET = "test-webhook-secret";
    private static final String USER_PASS = "ChapaRes#2026-Strong";

    @MockBean ChapaClient chapaClient;

    @Autowired ChapaPaymentService chapaPaymentService;
    @Autowired ChapaTransactionRepository chapaTransactionRepository;
    @Autowired StockReservationRepository stockReservationRepository;
    @Autowired WarehouseStockService warehouseStockService;
    @Autowired WarehouseStockRepository warehouseStockRepository;
    @Autowired StockMovementRepository stockMovementRepository;
    @Autowired SaleOrderRepository saleOrderRepository;
    @Autowired PaymentRepository paymentRepository;
    @Autowired JournalEntryRepository journalEntryRepository;
    @Autowired ProductService productService;
    @Autowired ProductRepository productRepository;
    @Autowired CategoryRepository categoryRepository;
    @Autowired WarehouseRepository warehouseRepository;
    @Autowired BranchRepository branchRepository;
    @Autowired OrganizationRepository organizationRepository;
    @Autowired UserRepository userRepository;
    @Autowired RoleRepository roleRepository;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired ObjectMapper json;

    private String adminToken;
    private Branch mainBranch;
    private Warehouse mainWarehouse;
    private Long categoryId;

    @BeforeEach
    void setUp() throws Exception {
        adminToken = loginAsSuperAdmin();
        mainBranch = branchRepository.findById("default-main").orElseThrow();
        mainWarehouse = mainBranch.getDefaultSellingWarehouse();
        assertNotNull(mainWarehouse);
        categoryId = categoryRepository.findAll().stream().findFirst().orElseThrow().getId();
    }

    private ProductDTO createProductWithStock(int qty, String price) {
        CreateProductRequest req = new CreateProductRequest();
        req.setSku("RES-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        req.setName("Reserved Product " + req.getSku());
        req.setCategoryId(categoryId);
        req.setPurchasePrice(new BigDecimal("50.00"));
        req.setSellingPrice(new BigDecimal(price));
        req.setInitialQuantity(qty);
        req.setWarehouseId(mainWarehouse.getId());
        return productService.createProduct(req);
    }

    private SaleOrderDTO createPosSale(String token, Long productId, int qty, String unitPrice, String method, String status) throws Exception {
        CreateSaleOrderItem item = new CreateSaleOrderItem();
        item.setProductId(productId);
        item.setQuantity(qty);
        item.setUnitPrice(new BigDecimal(unitPrice));

        CreateSaleOrderRequest req = new CreateSaleOrderRequest();
        req.setItems(List.of(item));
        req.setPaymentMethod(method);
        req.setPaymentStatus(status);
        req.setIdempotencyKey(UUID.randomUUID().toString());

        String body = mockMvc.perform(post("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.treeToValue(json.readTree(body).path("data"), SaleOrderDTO.class);
    }

    private ChapaInitializationResult initChapa(String token, Long saleId, BigDecimal amount, String idemKey) throws Exception {
        String payload = json.writeValueAsString(Map.of(
                "saleOrderId", saleId,
                "amount", amount,
                "currency", "ETB",
                "customerEmail", "buyer@example.com",
                "idempotencyKey", idemKey));
        String body = mockMvc.perform(post("/api/v1/payments/chapa/initialize")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.treeToValue(json.readTree(body).path("data"), ChapaInitializationResult.class);
    }

    private ChapaInitializeResponse okInit() {
        return new ChapaInitializeResponse("ok", "success",
                new ChapaInitializeResponse.Data("https://checkout.chapa.co/checkout/payment/test-checkout"));
    }

    private ChapaVerifyResponse verifyResp(String txRef, String amount, String currency, String status) {
        return new ChapaVerifyResponse("ok", "success", new ChapaVerifyResponse.Data(
                "Walk-in", "Customer", "buyer@example.com", currency, amount, "0.00",
                "test", "telebirr", "API", status, "AP-" + txRef, txRef, null, null));
    }

    private static String hmacSha256Hex(String secret, String message) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(message.getBytes(StandardCharsets.UTF_8)));
    }

    // =========================================================================
    // 1. Cash sale continues immediate deduction
    // =========================================================================

    @Test
    void cashSale_deductsPhysicalStockImmediately_andPostsCompletedPaymentAndJournal() throws Exception {
        ProductDTO product = createProductWithStock(10, "100.00");
        SaleOrderDTO sale = createPosSale(adminToken, product.getId(), 3, "100.00", "CASH", "PAID");

        assertEquals("PAID", sale.getStatus());
        assertEquals("PAID", sale.getPaymentStatus());
        assertEquals(7, warehouseStockService.physicalQuantityIn(product.getId(), mainWarehouse.getId()));
        assertEquals(0, warehouseStockService.reservedQuantityIn(product.getId(), mainWarehouse.getId()));
        assertEquals(7, warehouseStockService.quantityIn(product.getId(), mainWarehouse.getId()));
        assertEquals(1, paymentRepository.findBySaleOrderIdOrderByCreatedAtAsc(sale.getId()).stream()
                .filter(Payment::isCompleted).count());
        assertTrue(journalEntryRepository.existsBySourceTypeAndSourceIdAndStatus(
                "SALE", String.valueOf(sale.getId()), "POSTED"));
    }

    // =========================================================================
    // 2, 3, 4, 5. Exact 10 -> 3 reserved / 7 available -> verified 7 physical / 0 reserved
    // =========================================================================

    @Test
    void chapaSuccessFlow_reservesThenConsumesOnVerification_exactInventoryConsistency() throws Exception {
        ProductDTO product = createProductWithStock(10, "100.00");
        assertEquals(10, warehouseStockService.physicalQuantityIn(product.getId(), mainWarehouse.getId()));
        assertEquals(0, warehouseStockService.reservedQuantityIn(product.getId(), mainWarehouse.getId()));
        assertEquals(10, warehouseStockService.quantityIn(product.getId(), mainWarehouse.getId()));

        when(chapaClient.initializeTransaction(any())).thenReturn(okInit());

        // Step A: Create pending Chapa sale for 3 units (100 * 3 + 15% VAT = 345)
        SaleOrderDTO sale = createPosSale(adminToken, product.getId(), 3, "100.00", "CHAPA", "UNPAID");
        assertEquals("PENDING", sale.getStatus());
        assertEquals("UNPAID", sale.getPaymentStatus());
        assertEquals(0, sale.getAmountPaid().compareTo(BigDecimal.ZERO));

        // Step B: Initialize Chapa checkout
        ChapaInitializationResult init = initChapa(adminToken, sale.getId(), sale.getFinalAmount(), "idem-success-" + sale.getId());
        assertEquals("PENDING", init.status());
        assertNotNull(init.reservationExpiresAt());

        // While PENDING: physical == 10, reserved == 3, available == 7
        assertEquals(10, warehouseStockService.physicalQuantityIn(product.getId(), mainWarehouse.getId()));
        assertEquals(3, warehouseStockService.reservedQuantityIn(product.getId(), mainWarehouse.getId()));
        assertEquals(7, warehouseStockService.quantityIn(product.getId(), mainWarehouse.getId()));
        assertEquals(10, productRepository.findById(product.getId()).orElseThrow().getQuantity());

        // Verify POS product endpoint reports 7 available, 10 physical, 3 reserved
        String prodJson = mockMvc.perform(get("/api/v1/products/{id}", product.getId())
                        .param("warehouseId", String.valueOf(mainWarehouse.getId()))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode prodNode = json.readTree(prodJson).path("data");
        assertEquals(7, prodNode.path("quantity").asInt());
        assertEquals(10, prodNode.path("physicalQuantity").asInt());
        assertEquals(3, prodNode.path("reservedQuantity").asInt());
        assertEquals(7, prodNode.path("availableQuantity").asInt());

        // No physical movement, no completed payment, no posted journal yet
        assertEquals(0, stockMovementRepository.countByMovementGroup("SALE-" + sale.getId()));
        assertEquals(0, paymentRepository.sumCompletedForSale(sale.getId()).compareTo(BigDecimal.ZERO));
        assertFalse(journalEntryRepository.existsBySourceTypeAndSourceIdAndStatus("SALE", String.valueOf(sale.getId()), "POSTED"));

        // Another cashier cannot buy 8 units (only 7 available!)
        CreateSaleOrderItem overItem = new CreateSaleOrderItem();
        overItem.setProductId(product.getId());
        overItem.setQuantity(8);
        overItem.setUnitPrice(new BigDecimal("100.00"));
        CreateSaleOrderRequest overReq = new CreateSaleOrderRequest();
        overReq.setItems(List.of(overItem));
        overReq.setPaymentMethod("CASH");
        overReq.setPaymentStatus("PAID");
        mockMvc.perform(post("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(overReq)))
                .andExpect(status().isBadRequest());

        // Step C: Verified Chapa webhook arrives -> consumes reservation once
        when(chapaClient.verifyTransaction(init.txRef()))
                .thenReturn(verifyResp(init.txRef(), init.amount(), "ETB", "success"));
        String webhookBody = json.writeValueAsString(Map.of(
                "event", "charge.success",
                "type", "API",
                "tx_ref", init.txRef(),
                "reference", "AP-" + init.txRef(),
                "status", "success",
                "amount", init.amount(),
                "currency", "ETB",
                "mode", "test"));
        String sig = hmacSha256Hex(WEBHOOK_SECRET, webhookBody);

        mockMvc.perform(post("/api/v1/payments/chapa/webhook")
                        .header(ChapaWebhookSignatureVerifier.X_CHAPA_SIGNATURE_HEADER, sig)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(webhookBody))
                .andExpect(status().isOk());

        // Duplicate webhook delivery -> idempotent, no second deduction or payment!
        mockMvc.perform(post("/api/v1/payments/chapa/webhook")
                        .header(ChapaWebhookSignatureVerifier.X_CHAPA_SIGNATURE_HEADER, sig)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(webhookBody))
                .andExpect(status().isOk());

        // After verified payment: physical == 7, reserved == 0, available == 7
        assertEquals(7, warehouseStockService.physicalQuantityIn(product.getId(), mainWarehouse.getId()));
        assertEquals(0, warehouseStockService.reservedQuantityIn(product.getId(), mainWarehouse.getId()));
        assertEquals(7, warehouseStockService.quantityIn(product.getId(), mainWarehouse.getId()));
        assertEquals(7, productRepository.findById(product.getId()).orElseThrow().getQuantity());

        assertEquals(1, stockMovementRepository.countByMovementGroup("SALE-" + sale.getId()));
        assertEquals(1, paymentRepository.findBySaleOrderIdOrderByCreatedAtAsc(sale.getId()).stream()
                .filter(Payment::isCompleted).count());
        SaleOrder settledSale = saleOrderRepository.findById(sale.getId()).orElseThrow();
        assertEquals("PAID", settledSale.getStatus());
        assertEquals("PAID", settledSale.getPaymentStatus());
        assertTrue(journalEntryRepository.existsBySourceTypeAndSourceIdAndStatus("SALE", String.valueOf(sale.getId()), "POSTED"));
        List<StockReservation> resList = stockReservationRepository.findBySaleOrderIdOrderByIdAsc(sale.getId());
        assertEquals(1, resList.size());
        assertEquals(StockReservation.STATUS_CONSUMED, resList.get(0).getStatus());
        assertNotNull(resList.get(0).getConsumedAt());
    }

    // =========================================================================
    // 6. Failed Chapa payment releases reservation without deducting physical stock
    // =========================================================================

    @Test
    void chapaFailedPayment_releasesReservation_preserves10PhysicalAnd10Available() throws Exception {
        ProductDTO product = createProductWithStock(10, "100.00");
        when(chapaClient.initializeTransaction(any())).thenReturn(okInit());

        SaleOrderDTO sale = createPosSale(adminToken, product.getId(), 3, "100.00", "CHAPA", "UNPAID");
        ChapaInitializationResult init = initChapa(adminToken, sale.getId(), sale.getFinalAmount(), "idem-fail-" + sale.getId());

        assertEquals(10, warehouseStockService.physicalQuantityIn(product.getId(), mainWarehouse.getId()));
        assertEquals(3, warehouseStockService.reservedQuantityIn(product.getId(), mainWarehouse.getId()));
        assertEquals(7, warehouseStockService.quantityIn(product.getId(), mainWarehouse.getId()));

        when(chapaClient.verifyTransaction(init.txRef()))
                .thenReturn(verifyResp(init.txRef(), init.amount(), "ETB", "failed"));

        mockMvc.perform(get("/api/v1/payments/chapa/verify/{txRef}", init.txRef())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());

        // Released: physical == 10, reserved == 0, available == 10
        assertEquals(10, warehouseStockService.physicalQuantityIn(product.getId(), mainWarehouse.getId()));
        assertEquals(0, warehouseStockService.reservedQuantityIn(product.getId(), mainWarehouse.getId()));
        assertEquals(10, warehouseStockService.quantityIn(product.getId(), mainWarehouse.getId()));
        assertEquals(0, stockMovementRepository.countByMovementGroup("SALE-" + sale.getId()));
        assertEquals(0, paymentRepository.sumCompletedForSale(sale.getId()).compareTo(BigDecimal.ZERO));

        SaleOrder reloadedSale = saleOrderRepository.findById(sale.getId()).orElseThrow();
        assertEquals("CANCELLED", reloadedSale.getStatus());
        assertEquals(StockReservation.STATUS_RELEASED,
                stockReservationRepository.findBySaleOrderIdOrderByIdAsc(sale.getId()).get(0).getStatus());
    }

    // =========================================================================
    // 7. Abandoned / Expired reservation is automatically released
    // =========================================================================

    @Test
    void abandonedCheckout_expiredReservationIsAutomaticallyReleased() throws Exception {
        ProductDTO product = createProductWithStock(10, "100.00");
        when(chapaClient.initializeTransaction(any())).thenReturn(okInit());

        SaleOrderDTO sale = createPosSale(adminToken, product.getId(), 3, "100.00", "CHAPA", "UNPAID");
        ChapaInitializationResult init = initChapa(adminToken, sale.getId(), sale.getFinalAmount(), "idem-exp-" + sale.getId());

        assertEquals(10, warehouseStockService.physicalQuantityIn(product.getId(), mainWarehouse.getId()));
        assertEquals(3, warehouseStockService.reservedQuantityIn(product.getId(), mainWarehouse.getId()));
        assertEquals(7, warehouseStockService.quantityIn(product.getId(), mainWarehouse.getId()));

        // Simulate time passing beyond expiration
        LocalDateTime past = LocalDateTime.now().minusMinutes(20);
        for (StockReservation sr : stockReservationRepository.findBySaleOrderIdOrderByIdAsc(sale.getId())) {
            sr.setExpiresAt(past);
            stockReservationRepository.save(sr);
        }
        ChapaTransaction tx = chapaTransactionRepository.findByTxRef(init.txRef()).orElseThrow();
        tx.setReservationExpiresAt(past);
        chapaTransactionRepository.save(tx);

        int reclaimed = chapaPaymentService.reclaimExpiredReservations();
        assertTrue(reclaimed >= 1);

        // Idempotent second sweep releases 0
        assertEquals(0, chapaPaymentService.reclaimExpiredReservations());

        // After expiration: physical == 10, reserved == 0, available == 10
        assertEquals(10, warehouseStockService.physicalQuantityIn(product.getId(), mainWarehouse.getId()));
        assertEquals(0, warehouseStockService.reservedQuantityIn(product.getId(), mainWarehouse.getId()));
        assertEquals(10, warehouseStockService.quantityIn(product.getId(), mainWarehouse.getId()));
        assertEquals(0, stockMovementRepository.countByMovementGroup("SALE-" + sale.getId()));
        assertEquals(ChapaTransaction.Status.EXPIRED,
                chapaTransactionRepository.findByTxRef(init.txRef()).orElseThrow().getStatus());
        assertEquals("CANCELLED", saleOrderRepository.findById(sale.getId()).orElseThrow().getStatus());
    }

    // =========================================================================
    // 9, 10, 11, 12. Invalid webhook, wrong amount, wrong currency, wrong txRef
    // =========================================================================

    @Test
    void invalidWebhookAndMismatchedVerifications_areRejectedWithoutConsumingStock() throws Exception {
        ProductDTO product = createProductWithStock(10, "100.00");
        when(chapaClient.initializeTransaction(any())).thenReturn(okInit());
        SaleOrderDTO sale = createPosSale(adminToken, product.getId(), 3, "100.00", "CHAPA", "UNPAID");
        ChapaInitializationResult init = initChapa(adminToken, sale.getId(), sale.getFinalAmount(), "idem-sec-" + sale.getId());

        // Invalid signature -> 401
        mockMvc.perform(post("/api/v1/payments/chapa/webhook")
                        .header(ChapaWebhookSignatureVerifier.X_CHAPA_SIGNATURE_HEADER, "deadbeef")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tx_ref\":\"" + init.txRef() + "\",\"status\":\"success\"}"))
                .andExpect(status().isUnauthorized());

        // Wrong amount
        when(chapaClient.verifyTransaction(init.txRef()))
                .thenReturn(verifyResp(init.txRef(), "1.00", "ETB", "success"));
        var wrongAmt = chapaPaymentService.verifyAndSettleForSystem(init.txRef(), "sys", "test");
        assertFalse(wrongAmt.verified());

        // Wrong currency
        when(chapaClient.verifyTransaction(init.txRef()))
                .thenReturn(verifyResp(init.txRef(), init.amount(), "USD", "success"));
        var wrongCur = chapaPaymentService.verifyAndSettleForSystem(init.txRef(), "sys", "test");
        assertFalse(wrongCur.verified());

        // Wrong txRef returned by provider
        when(chapaClient.verifyTransaction(init.txRef()))
                .thenReturn(verifyResp("SF-OTHER", init.amount(), "ETB", "success"));
        var wrongRef = chapaPaymentService.verifyAndSettleForSystem(init.txRef(), "sys", "test");
        assertFalse(wrongRef.verified());

        assertEquals(10, warehouseStockService.physicalQuantityIn(product.getId(), mainWarehouse.getId()));
        assertEquals(3, warehouseStockService.reservedQuantityIn(product.getId(), mainWarehouse.getId()));
    }

    // =========================================================================
    // 13. Cross-tenant payment access rejected
    // =========================================================================

    @Test
    void crossTenantAccess_rejected() throws Exception {
        ProductDTO product = createProductWithStock(10, "100.00");
        when(chapaClient.initializeTransaction(any())).thenReturn(okInit());
        SaleOrderDTO sale = createPosSale(adminToken, product.getId(), 2, "100.00", "CHAPA", "UNPAID");
        ChapaInitializationResult init = initChapa(adminToken, sale.getId(), sale.getFinalAmount(), "idem-tenant-" + sale.getId());

        String tenantB = "tenant-b-" + UUID.randomUUID().toString().substring(0, 6);
        Organization orgB = new Organization();
        orgB.setTenantId(tenantB);
        orgB.setName("Tenant B");
        orgB.setSlug(tenantB);
        organizationRepository.saveAndFlush(orgB);

        Role cashierRole = roleRepository.findByName("CASHIER").orElseThrow();
        User userB = TenantContext.callAs(tenantB, () -> userRepository.saveAndFlush(User.builder()
                .username("userb-" + UUID.randomUUID().toString().substring(0, 6))
                .firstName("B").lastName("User")
                .email("userb-" + UUID.randomUUID().toString().substring(0, 6) + "@example.com")
                .passwordHash(passwordEncoder.encode(USER_PASS))
                .role(cashierRole).status(UserStatus.ACTIVE).tenantId(tenantB).build()));
        String tokenB = login(userB.getEmail(), USER_PASS);

        mockMvc.perform(get("/api/v1/payments/chapa/transactions/{txRef}", init.txRef())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isForbidden());
    }

    // =========================================================================
    // 14 & 15. Concurrency: final unit race & confirmation-vs-expiry race
    // =========================================================================

    @Test
    void concurrentSales_cannotOversellFinalUnit() throws Exception {
        ProductDTO product = createProductWithStock(1, "100.00");

        int threads = 4;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger createdCount = new AtomicInteger();
        AtomicInteger rejectedCount = new AtomicInteger();

        try {
            Future<?>[] futures = new Future<?>[threads];
            for (int i = 0; i < threads; i++) {
                final String method = (i % 2 == 0) ? "CHAPA" : "CASH";
                final String pStatus = (i % 2 == 0) ? "UNPAID" : "PAID";
                futures[i] = pool.submit(() -> {
                    try {
                        start.await();
                        createPosSale(adminToken, product.getId(), 1, "100.00", method, pStatus);
                        createdCount.incrementAndGet();
                    } catch (Throwable t) {
                        rejectedCount.incrementAndGet();
                    }
                });
            }
            start.countDown();
            for (Future<?> f : futures) {
                f.get(30, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        assertEquals(1, createdCount.get(), "Exactly one sale may acquire the final unit");
        assertEquals(threads - 1, rejectedCount.get());
        assertTrue(warehouseStockService.physicalQuantityIn(product.getId(), mainWarehouse.getId()) >= 0);
        assertEquals(0, warehouseStockService.quantityIn(product.getId(), mainWarehouse.getId()));
    }

    @Test
    void confirmationAndExpiryRace_handledSafelyWithoutDoubleConsumeOrNegativeStock() throws Exception {
        ProductDTO product = createProductWithStock(10, "100.00");
        when(chapaClient.initializeTransaction(any())).thenReturn(okInit());
        SaleOrderDTO sale = createPosSale(adminToken, product.getId(), 3, "100.00", "CHAPA", "UNPAID");
        ChapaInitializationResult init = initChapa(adminToken, sale.getId(), sale.getFinalAmount(), "idem-race-" + sale.getId());

        // Force expiry in the past right as verification also runs
        LocalDateTime past = LocalDateTime.now().minusMinutes(20);
        for (StockReservation sr : stockReservationRepository.findBySaleOrderIdOrderByIdAsc(sale.getId())) {
            sr.setExpiresAt(past);
            stockReservationRepository.save(sr);
        }
        ChapaTransaction tx = chapaTransactionRepository.findByTxRef(init.txRef()).orElseThrow();
        tx.setReservationExpiresAt(past);
        chapaTransactionRepository.save(tx);

        when(chapaClient.verifyTransaction(init.txRef()))
                .thenReturn(verifyResp(init.txRef(), init.amount(), "ETB", "success"));

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<?> f1 = pool.submit(() -> {
                start.await();
                chapaPaymentService.verifyAndSettleForSystem(init.txRef(), "sys-webhook", "webhook");
                return null;
            });
            Future<?> f2 = pool.submit(() -> {
                start.await();
                chapaPaymentService.reclaimExpiredReservations();
                return null;
            });
            start.countDown();
            f1.get(30, TimeUnit.SECONDS);
            f2.get(30, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        // Regardless of which thread won first, late recovery ensures payment succeeded -> 7 physical, 0 reserved, 1 movement, 1 payment
        assertEquals(7, warehouseStockService.physicalQuantityIn(product.getId(), mainWarehouse.getId()));
        assertEquals(0, warehouseStockService.reservedQuantityIn(product.getId(), mainWarehouse.getId()));
        assertEquals(1, stockMovementRepository.countByMovementGroup("SALE-" + sale.getId()));
        assertEquals(1, paymentRepository.findBySaleOrderIdOrderByCreatedAtAsc(sale.getId()).stream()
                .filter(Payment::isCompleted).count());
    }

    // =========================================================================
    // 17. Late payment after expiration recovery policy
    // =========================================================================

    @Test
    void latePaymentAfterExpiry_whenStockUnavailable_marksReconciliationAndNeverCreatesNegativeStock() throws Exception {
        ProductDTO product = createProductWithStock(5, "100.00");
        when(chapaClient.initializeTransaction(any())).thenReturn(okInit());
        SaleOrderDTO sale = createPosSale(adminToken, product.getId(), 4, "100.00", "CHAPA", "UNPAID");
        ChapaInitializationResult init = initChapa(adminToken, sale.getId(), sale.getFinalAmount(), "idem-late-" + sale.getId());

        // Expire the reservation
        LocalDateTime past = LocalDateTime.now().minusMinutes(20);
        for (StockReservation sr : stockReservationRepository.findBySaleOrderIdOrderByIdAsc(sale.getId())) {
            sr.setExpiresAt(past);
            stockReservationRepository.save(sr);
        }
        ChapaTransaction tx = chapaTransactionRepository.findByTxRef(init.txRef()).orElseThrow();
        tx.setReservationExpiresAt(past);
        chapaTransactionRepository.save(tx);
        chapaPaymentService.reclaimExpiredReservations();

        // Another customer buys 3 units with CASH -> only 2 units remain in warehouse
        createPosSale(adminToken, product.getId(), 3, "100.00", "CASH", "PAID");
        assertEquals(2, warehouseStockService.physicalQuantityIn(product.getId(), mainWarehouse.getId()));

        // Late Chapa webhook/verification succeeds for the original 4 units!
        when(chapaClient.verifyTransaction(init.txRef()))
                .thenReturn(verifyResp(init.txRef(), init.amount(), "ETB", "success"));
        ChapaVerificationResult result = chapaPaymentService.verifyAndSettleForSystem(init.txRef(), "sys", "webhook");

        assertTrue(result.verified());
        assertTrue(result.reconciliationRequired());
        assertNotNull(result.reconciliationNote());

        // Physical stock MUST NOT go negative; remains 2!
        assertEquals(2, warehouseStockService.physicalQuantityIn(product.getId(), mainWarehouse.getId()));
        assertEquals(0, stockMovementRepository.countByMovementGroup("SALE-" + sale.getId()));
        // Payment is recorded so finance can issue refund/manual resolution, while SaleOrder stays non-PAID
        assertEquals(1, paymentRepository.findBySaleOrderIdOrderByCreatedAtAsc(sale.getId()).stream()
                .filter(Payment::isCompleted).count());
        assertNotEquals("PAID", saleOrderRepository.findById(sale.getId()).orElseThrow().getStatus());
        assertTrue(chapaTransactionRepository.findByTxRef(init.txRef()).orElseThrow().isReconciliationRequired());
    }

    // =========================================================================
    // 18. Multi-item failure rolls back atomically with zero partial reservations
    // =========================================================================

    @Test
    void multiItemOrderWithInsufficientSecondItem_rollsBackWithZeroPartialReservations() throws Exception {
        ProductDTO p1 = createProductWithStock(10, "100.00");
        ProductDTO p2 = createProductWithStock(1, "100.00");

        CreateSaleOrderItem i1 = new CreateSaleOrderItem();
        i1.setProductId(p1.getId());
        i1.setQuantity(3);
        i1.setUnitPrice(new BigDecimal("100.00"));

        CreateSaleOrderItem i2 = new CreateSaleOrderItem();
        i2.setProductId(p2.getId());
        i2.setQuantity(5); // exceeds 1 available
        i2.setUnitPrice(new BigDecimal("100.00"));

        CreateSaleOrderRequest req = new CreateSaleOrderRequest();
        req.setItems(List.of(i1, i2));
        req.setPaymentMethod("CHAPA");
        req.setPaymentStatus("UNPAID");
        req.setIdempotencyKey(UUID.randomUUID().toString());

        mockMvc.perform(post("/api/v1/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

        assertEquals(0, warehouseStockService.reservedQuantityIn(p1.getId(), mainWarehouse.getId()));
        assertEquals(0, warehouseStockService.reservedQuantityIn(p2.getId(), mainWarehouse.getId()));
        assertEquals(10, warehouseStockService.quantityIn(p1.getId(), mainWarehouse.getId()));
        assertEquals(1, warehouseStockService.quantityIn(p2.getId(), mainWarehouse.getId()));
    }

    // =========================================================================
    // 19. Cancel reconciliation endpoint reconciles with Chapa before releasing
    // =========================================================================

    @Test
    void cancelEndpoint_reconcilesWithChapa_settlesIfPaid_orReleasesIfCancelled() throws Exception {
        ProductDTO product = createProductWithStock(10, "100.00");
        when(chapaClient.initializeTransaction(any())).thenReturn(okInit());

        // Case A: Chapa actually succeeded -> cancel reconciles and settles instead of losing payment!
        SaleOrderDTO salePaid = createPosSale(adminToken, product.getId(), 2, "100.00", "CHAPA", "UNPAID");
        ChapaInitializationResult initPaid = initChapa(adminToken, salePaid.getId(), salePaid.getFinalAmount(), "idem-can-paid-" + salePaid.getId());
        when(chapaClient.verifyTransaction(initPaid.txRef()))
                .thenReturn(verifyResp(initPaid.txRef(), initPaid.amount(), "ETB", "success"));

        String paidRes = mockMvc.perform(post("/api/v1/payments/chapa/cancel/{txRef}", initPaid.txRef())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(json.readTree(paidRes).path("data").path("verified").asBoolean());
        assertEquals(8, warehouseStockService.physicalQuantityIn(product.getId(), mainWarehouse.getId()));

        // Case B: Chapa confirms cancelled -> reservation released, physical still 8
        SaleOrderDTO saleCancelled = createPosSale(adminToken, product.getId(), 3, "100.00", "CHAPA", "UNPAID");
        ChapaInitializationResult initCan = initChapa(adminToken, saleCancelled.getId(), saleCancelled.getFinalAmount(), "idem-can-2-" + saleCancelled.getId());
        when(chapaClient.verifyTransaction(initCan.txRef()))
                .thenReturn(verifyResp(initCan.txRef(), initCan.amount(), "ETB", "cancelled"));

        String canRes = mockMvc.perform(post("/api/v1/payments/chapa/cancel/{txRef}", initCan.txRef())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals("CANCELLED", json.readTree(canRes).path("data").path("status").asText());
        assertEquals(8, warehouseStockService.physicalQuantityIn(product.getId(), mainWarehouse.getId()));
        assertEquals(0, warehouseStockService.reservedQuantityIn(product.getId(), mainWarehouse.getId()));
        assertEquals(8, warehouseStockService.quantityIn(product.getId(), mainWarehouse.getId()));
    }
}
