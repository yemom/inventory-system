package com.inventory.backend.chapa;

import com.inventory.backend.base.BaseIntegrationTest;
import com.inventory.backend.model.Customer;
import com.inventory.backend.model.Role;
import com.inventory.backend.model.SaleOrder;
import com.inventory.backend.model.User;
import com.inventory.backend.model.UserStatus;
import com.inventory.backend.model.Warehouse;
import com.inventory.backend.repository.CustomerRepository;
import com.inventory.backend.repository.RoleRepository;
import com.inventory.backend.repository.SaleOrderRepository;
import com.inventory.backend.repository.UserRepository;
import com.inventory.backend.repository.WarehouseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Payment retry / idempotency lifecycle.
 *
 * <ul>
 *   <li>Double-click protection: identical concurrent requests create one transaction.</li>
 *   <li>Repeated identical requests: return the existing active checkout, no second provider call.</li>
 *   <li>Failed initialization: does NOT permanently block; a new attempt with a fresh key succeeds.</li>
 *   <li>Expired / terminal transaction: not reused as an active checkout; new attempt succeeds.</li>
 *   <li>Ambiguous initialization timeout: provider outcome unknown, reservation kept, no auto-retry;
 *       reconcile via Chapa verification before a new attempt.</li>
 *   <li>Active pending checkout reuse: no additional checkout generated.</li>
 *   <li>Concurrent attempts with identical and different keys.</li>
 * </ul>
 */
@SpringBootTest(properties = {
        "chapa.enabled=true", "chapa.mode=sandbox", "chapa.secret-key=CHASECK_TEST-fake",
        "chapa.callback-url=http://localhost:8081/api/v1/payments/chapa/callback",
        "chapa.return-url=http://localhost:3000/payments/chapa/return",
        "chapa.webhook-secret=test-webhook-secret"
})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_CLASS)
class ChapaRetryLifecycleIntegrationTest extends BaseIntegrationTest {

    @MockBean ChapaClient chapaClient;
    @Autowired ChapaPaymentService chapaPaymentService;
    @Autowired ChapaTransactionRepository chapaTransactionRepository;
    @Autowired SaleOrderRepository saleOrderRepository;
    @Autowired UserRepository userRepository;
    @Autowired RoleRepository roleRepository;
    @Autowired WarehouseRepository warehouseRepository;
    @Autowired CustomerRepository customerRepository;

    private Role role;
    private Warehouse warehouse;

    @BeforeEach
    void setUp() {
        role = roleRepository.findByName("CASHIER").orElseGet(() ->
                roleRepository.save(Role.builder().name("CASHIER").permissions(Set.of()).build()));
        warehouse = warehouseRepository.save(Warehouse.builder().name("W-" + System.nanoTime()).build());
    }

    private User user(String username) {
        return userRepository.saveAndFlush(User.builder()
                .username(username + System.nanoTime()).firstName("T").lastName("U")
                .email(username + System.nanoTime() + "@example.com").passwordHash("x").role(role)
                .status(UserStatus.ACTIVE).tenantId("default").build());
    }

    private SaleOrder sale(User createdBy) {
        Customer customer = customerRepository.saveAndFlush(Customer.builder()
                .customerNumber("C-" + System.nanoTime()).name("Test Customer")
                .email("customer@example.com").build());
        return saleOrderRepository.saveAndFlush(SaleOrder.builder()
                .orderNumber("SO-RTY-" + System.nanoTime()).customerName("Test Customer").customer(customer)
                .totalAmount(new BigDecimal("100.00")).finalAmount(new BigDecimal("100.00"))
                .amountPaid(BigDecimal.ZERO).paymentStatus("UNPAID").status("PENDING").createdBy(createdBy)
                .warehouse(warehouse).build());
    }

    private ChapaPaymentService.ChapaInitializeCommand cmd(Long saleId, String amount, String key) {
        return new ChapaPaymentService.ChapaInitializeCommand(saleId, new BigDecimal(amount), "ETB",
                null, null, null, null, key);
    }

    @Test
    void repeatedIdenticalRequests_returnExistingCheckout_noSecondProviderCall() {
        User owner = user("owner");
        SaleOrder sale = sale(owner);
        String key = "rt-repeated-" + System.nanoTime();
        when(chapaClient.initializeTransaction(any())).thenReturn(new ChapaInitializeResponse("ok", "success",
                new ChapaInitializeResponse.Data("https://checkout.chapa.co/checkout/payment/first")));

        ChapaInitializationResult first = chapaPaymentService.initialize(cmd(sale.getId(), "10.00", key), owner, "default");
        ChapaInitializationResult dup = chapaPaymentService.initialize(cmd(sale.getId(), "10.00", key), owner, "default");

        assertTrue(dup.duplicate());
        assertEquals(first.txRef(), dup.txRef());
        assertEquals(first.checkoutUrl(), dup.checkoutUrl());
        assertTrue(first.checkoutUrl().startsWith("https://checkout.chapa.co/"));
        verify(chapaClient, times(1)).initializeTransaction(any());
    }

    @Test
    void failedInitialization_doesNotBlock_newAttemptSucceeds() {
        User owner = user("owner");
        SaleOrder sale = sale(owner);
        String key1 = "rt-fail-1-" + System.nanoTime();
        String key2 = "rt-fail-2-" + System.nanoTime();

        // first call throws an explicit provider rejection; second call succeeds
        var once = new java.util.concurrent.atomic.AtomicBoolean(true);
        when(chapaClient.initializeTransaction(any())).thenAnswer(inv -> {
            if (once.getAndSet(false)) {
                throw new ChapaApiException("provider rejected", 400, null);
            }
            return new ChapaInitializeResponse("ok", "success",
                    new ChapaInitializeResponse.Data("https://checkout.chapa.co/checkout/payment/retry"));
        });

        assertThrows(ChapaInitializationException.class,
                () -> chapaPaymentService.initialize(cmd(sale.getId(), "10.00", key1), owner, "default"));

        // the failed transaction is terminal; a NEW attempt with a fresh key succeeds
        ChapaInitializationResult retry = chapaPaymentService.initialize(cmd(sale.getId(), "10.00", key2), owner, "default");
        assertFalse(retry.duplicate());
        assertEquals("https://checkout.chapa.co/checkout/payment/retry", retry.checkoutUrl());
        assertEquals(ChapaTransaction.Status.PENDING.name(), retry.status());
    }

    @Test
    void terminalExpiredTransaction_notReused_newAttemptSucceeds() {
        User owner = user("owner");
        SaleOrder sale = sale(owner);
        String key1 = "rt-exp-1-" + System.nanoTime();
        String key2 = "rt-exp-2-" + System.nanoTime();

        // create + mark EXPIRED (terminal)
        when(chapaClient.initializeTransaction(any())).thenReturn(new ChapaInitializeResponse("ok", "success",
                new ChapaInitializeResponse.Data("https://checkout.chapa.co/checkout/payment/expired")));
        ChapaInitializationResult first = chapaPaymentService.initialize(cmd(sale.getId(), "10.00", key1), owner, "default");
        ChapaTransaction tx = chapaTransactionRepository.findByTxRef(first.txRef()).orElseThrow();
        tx.setStatus(ChapaTransaction.Status.EXPIRED);
        tx.setFailureReason("expired");
        chapaTransactionRepository.save(tx);

        // fresh attempt with a new key succeeds
        when(chapaClient.initializeTransaction(any())).thenReturn(new ChapaInitializeResponse("ok", "success",
                new ChapaInitializeResponse.Data("https://checkout.chapa.co/checkout/payment/fresh")));
        ChapaInitializationResult fresh = chapaPaymentService.initialize(cmd(sale.getId(), "10.00", key2), owner, "default");
        assertFalse(fresh.duplicate());
        assertNotEquals(first.txRef(), fresh.txRef());
    }

    @Test
    void ambiguousInitializationTimeout_reservationKept_noAutoRetry_reconcilable() {
        User owner = user("owner");
        SaleOrder sale = sale(owner);
        String key = "rt-amb-" + System.nanoTime();

        // network timeout / 5xx -> ambiguous; provider may have created it
        when(chapaClient.initializeTransaction(any())).thenThrow(new ChapaInitializationException(
                "connect timeout", null, true));

        ChapaInitializationException e = assertThrows(ChapaInitializationException.class,
                () -> chapaPaymentService.initialize(cmd(sale.getId(), "10.00", key), owner, "default"));
        assertTrue(e.isAmbiguous());

        // reservation kept as PENDING + ambiguous; not released, not marked failed
        ChapaTransaction tx = chapaTransactionRepository.findByTxRef(
                chapaTransactionRepository.findByTenantIdAndIdempotencyKey("default", key).get(0).getTxRef())
                .orElseThrow();
        assertEquals(ChapaTransaction.Status.PENDING, tx.getStatus());
        assertTrue(tx.isInitializationAmbiguous());
        assertNull(tx.getCheckoutUrl()); // nothing to redirect to yet

        // reconciliation via Chapa verification resolves it
        when(chapaClient.verifyTransaction(anyString())).thenReturn(new ChapaVerifyResponse("ok", "success",
                new ChapaVerifyResponse.Data(null, null, null, "ETB", "10.00", null, "test", null, "API",
                        "success", "ref-1", tx.getTxRef(), null, null)));
        ChapaVerificationResult reconciled = chapaPaymentService.reconcileAmbiguousInitialization(tx.getTxRef(), "default");
        assertEquals(ChapaTransaction.Status.COMPLETED, reconciled.status());
        assertTrue(reconciled.verified());
    }

    @Test
    void activePendingCheckoutReuse_noAdditionalCheckout() {
        User owner = user("owner");
        SaleOrder sale = sale(owner);
        String key = "rt-pend-" + System.nanoTime();
        when(chapaClient.initializeTransaction(any())).thenReturn(new ChapaInitializeResponse("ok", "success",
                new ChapaInitializeResponse.Data("https://checkout.chapa.co/checkout/payment/active")));

        ChapaInitializationResult first = chapaPaymentService.initialize(cmd(sale.getId(), "10.00", key), owner, "default");
        assertFalse(first.duplicate());

        // re-request same key while PENDING -> returns existing checkout, no second provider call
        ChapaInitializationResult again = chapaPaymentService.initialize(cmd(sale.getId(), "10.00", key), owner, "default");
        assertTrue(again.duplicate());
        assertEquals(first.txRef(), again.txRef());
        verify(chapaClient, times(1)).initializeTransaction(any());
    }

    @Test
    void concurrentIdenticalKeys_oneTransaction() throws Exception {
        User owner = user("owner");
        SaleOrder sale = sale(owner);
        String key = "rt-conc-key";
        when(chapaClient.initializeTransaction(any())).thenReturn(new ChapaInitializeResponse("ok", "success",
                new ChapaInitializeResponse.Data("https://checkout.chapa.co/checkout/payment/conc")));

        int threads = 5;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger created = new AtomicInteger();
        AtomicInteger dup = new AtomicInteger();
        java.util.List<Throwable> errors = new java.util.concurrent.CopyOnWriteArrayList<>();
        try {
            Future<?>[] futures = new Future<?>[threads];
            for (int i = 0; i < threads; i++) {
                futures[i] = pool.submit(() -> {
                    try {
                        start.await();
                        ChapaInitializationResult r = chapaPaymentService.initialize(
                                cmd(sale.getId(), "10.00", key), owner, "default");
                        if (r.duplicate()) dup.incrementAndGet(); else created.incrementAndGet();
                    } catch (Throwable t) {
                        errors.add(t);
                    }
                });
            }
            start.countDown();
            for (Future<?> f : futures) f.get(30, TimeUnit.SECONDS);
        } finally { pool.shutdownNow(); }
        if (!errors.isEmpty()) {
            throw new AssertionError("concurrent threads threw: " + errors.get(0).getMessage(), errors.get(0));
        }

        assertEquals(1, created.get());
        assertEquals(threads - 1, dup.get());
        assertEquals(1, chapaTransactionRepository.findByTenantIdAndIdempotencyKey("default", key).size());
    }

    @Test
    void concurrentDifferentKeys_separateTransactions() throws Exception {
        User owner = user("owner");
        SaleOrder sale = sale(owner);
        when(chapaClient.initializeTransaction(any())).thenReturn(new ChapaInitializeResponse("ok", "success",
                new ChapaInitializeResponse.Data("https://checkout.chapa.co/checkout/payment/dk")));

        assertTrue(saleOrderRepository.findById(sale.getId()).isPresent(), "sale must exist");

        int threads = 4;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger success = new AtomicInteger();
        java.util.List<String> txRefs = new java.util.concurrent.CopyOnWriteArrayList<>();
        try {
            Future<?>[] futures = new Future<?>[threads];
            for (int i = 0; i < threads; i++) {
                final String k = "rt-dk-" + i + "-" + System.nanoTime();
                futures[i] = pool.submit(() -> {
                    try {
                        start.await();
                        ChapaInitializationResult r = chapaPaymentService.initialize(
                                cmd(sale.getId(), "10.00", k), owner, "default");
                        if (!r.duplicate()) {
                            success.incrementAndGet();
                            txRefs.add(r.txRef());
                        }
                    } catch (Exception ignored) {
                        // rejected for exceeding balance; expected once balance is consumed
                    }
                });
            }
            start.countDown();
            for (Future<?> f : futures) f.get(30, TimeUnit.SECONDS);
        } finally { pool.shutdownNow(); }

        // outstanding is 100.00; each attempt reserves 10.00. With sale-row locking they
        // serialize, so all 4 can succeed (40.00 <= 100.00), each with a distinct key/tx_ref.
        assertTrue(success.get() >= 1);
        assertEquals(threads, txRefs.size(), "each distinct key produced a distinct transaction");
        assertEquals(threads, txRefs.stream().distinct().count(), "tx_refs are unique");
    }
}
