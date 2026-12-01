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
import com.inventory.backend.tenant.TenantContext;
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
 * REGRESSION: idempotency is NOT authorization. A duplicate key cannot bypass
 * sale-ownership / branch / tenant checks, cannot address another sale, cannot
 * change amount/currency, and never discloses another tenant's checkout URL.
 * Real database; concurrency-safe.
 */
@SpringBootTest(properties = {
        "chapa.enabled=true", "chapa.mode=sandbox", "chapa.secret-key=CHASECK_TEST-fake",
        "chapa.callback-url=http://localhost:8081/api/v1/payments/chapa/callback",
        "chapa.return-url=http://localhost:3000/payments/chapa/return",
        "chapa.webhook-secret=test-webhook-secret"
})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_CLASS)
class ChapaIdempotencyAuthorizationIntegrationTest extends BaseIntegrationTest {

    @MockBean ChapaClient chapaClient;
    @Autowired ChapaPaymentService chapaPaymentService;
    @Autowired ChapaTransactionRepository chapaTransactionRepository;
    @Autowired SaleOrderRepository saleOrderRepository;
    @Autowired CustomerRepository customerRepository;
    @Autowired UserRepository userRepository;
    @Autowired RoleRepository roleRepository;
    @Autowired WarehouseRepository warehouseRepository;

    private Role role;
    private Warehouse mainBranch;
    private Warehouse otherBranch;

    @BeforeEach
    void setUp() {
        role = roleRepository.findByName("CASHIER").orElseGet(() ->
                roleRepository.save(Role.builder().name("CASHIER").permissions(Set.of()).build()));
        mainBranch = warehouseRepository.save(Warehouse.builder().name("Main-" + System.nanoTime()).build());
        otherBranch = warehouseRepository.save(Warehouse.builder().name("Other-" + System.nanoTime()).build());
        when(chapaClient.initializeTransaction(any())).thenReturn(new ChapaInitializeResponse("ok", "success",
                new ChapaInitializeResponse.Data("https://checkout.chapa.co/checkout/payment/secret-checkout")));
    }

    private User user(String username, String tenant, Warehouse warehouse, String branch) {
        String wname = warehouse == null ? null : warehouse.getName();
        return TenantContext.callAs(tenant, () -> userRepository.save(User.builder()
                .username(username + System.nanoTime()).firstName("T").lastName("U")
                .email(username + System.nanoTime() + "@example.com").passwordHash("x").role(role)
                .status(UserStatus.ACTIVE).tenantId(tenant)
                .warehouse(wname).branch(branch).build()));
    }

    private SaleOrder sale(User createdBy, Warehouse warehouse, String tenantSuffix) {
        Customer customer = customerRepository.save(Customer.builder()
                .customerNumber("C-" + System.nanoTime()).name("Test Customer").email("customer@example.com").build());
        return saleOrderRepository.save(SaleOrder.builder()
                .orderNumber("SO-IDEM-" + System.nanoTime() + tenantSuffix).customerName("Test Customer").customer(customer)
                .totalAmount(new BigDecimal("100.00")).finalAmount(new BigDecimal("100.00"))
                .amountPaid(BigDecimal.ZERO).paymentStatus("UNPAID").status("PENDING").createdBy(createdBy)
                .warehouse(warehouse).build());
    }

    private ChapaPaymentService.ChapaInitializeCommand cmd(Long saleId, String amount, String currency, String key) {
        return new ChapaPaymentService.ChapaInitializeCommand(saleId, new BigDecimal(amount), currency,
                null, null, null, null, key);
    }

    // 1. authorized user can retrieve their own existing transaction
    @Test
    void authorizedUser_canRetrieveOwnExisting() {
        String key = "k1-auth-" + System.nanoTime();
        User owner = user("owner", "default", mainBranch, null);
        SaleOrder sale = sale(owner, mainBranch, "");
        ChapaInitializationResult first = chapaPaymentService.initialize(cmd(sale.getId(), "100.00", "ETB", key), owner, "default");
        ChapaInitializationResult dup = chapaPaymentService.initialize(cmd(sale.getId(), "100.00", "ETB", key), owner, "default");
        assertTrue(dup.duplicate());
        assertEquals(first.txRef(), dup.txRef());
        assertEquals(first.checkoutUrl(), dup.checkoutUrl());
        verify(chapaClient, times(1)).initializeTransaction(any()); // no second provider call
    }

    // 2. another branch cannot retrieve
    @Test
    void anotherBranch_cannotRetrieve() {
        String key = "k1-branch-" + System.nanoTime();
        User owner = user("owner", "default", mainBranch, null);
        SaleOrder sale = sale(owner, mainBranch, "");
        chapaPaymentService.initialize(cmd(sale.getId(), "100.00", "ETB", key), owner, "default");
        // user restricted to a DIFFERENT branch, same tenant, same key
        User otherBranchUser = user("other", "default", otherBranch, null);
        assertThrows(ChapaAccessDeniedException.class,
                () -> chapaPaymentService.initialize(cmd(sale.getId(), "100.00", "ETB", key), otherBranchUser, "default"));
    }

    // 3. another tenant cannot retrieve; no disclosure
    @Test
    void anotherTenant_cannotRetrieve_noDisclosure() {
        String key = "k1-tenant-" + System.nanoTime();
        Warehouse tenantWarehouse = TenantContext.callAs("tenantA", () -> warehouseRepository.save(
                Warehouse.builder().name("Tenant-A-" + System.nanoTime()).build()));
        User owner = user("owner", "tenantA", tenantWarehouse, null);
        SaleOrder sale = TenantContext.callAs("tenantA", () -> sale(owner, tenantWarehouse, "A"));
        ChapaInitializationResult first = chapaPaymentService.initialize(cmd(sale.getId(), "100.00", "ETB", key), owner, "tenantA");
        // attacker in tenantB, same key
        User attacker = user("attacker", "tenantB", mainBranch, null);
        ChapaException e = assertThrows(ChapaException.class,
                () -> chapaPaymentService.initialize(cmd(sale.getId(), "100.00", "ETB", key), attacker, "tenantB"));
        // no checkout URL or transaction details in the error
        assertFalse(e.getMessage().contains("checkout"));
        assertFalse(e.getMessage().contains(first.txRef()));
        assertFalse(e.getMessage().contains("secret-checkout"));
    }

    // 4. reusing a key with a different sale is rejected
    @Test
    void reuseKey_differentSale_rejected() {
        User owner = user("owner", "default", mainBranch, null);
        SaleOrder sale1 = sale(owner, mainBranch, "");
        SaleOrder sale2 = sale(owner, mainBranch, "");
        chapaPaymentService.initialize(cmd(sale1.getId(), "100.00", "ETB", "shared-key"), owner, "default");
        ChapaPaymentException e = assertThrows(ChapaPaymentException.class,
                () -> chapaPaymentService.initialize(cmd(sale2.getId(), "100.00", "ETB", "shared-key"), owner, "default"));
        assertTrue(e.getMessage().toLowerCase().contains("sale"));
    }

    // 5. reusing a key with a different amount is rejected
    @Test
    void reuseKey_differentAmount_rejected() {
        String key = "k1-amt-" + System.nanoTime();
        User owner = user("owner", "default", mainBranch, null);
        SaleOrder sale = sale(owner, mainBranch, "");
        chapaPaymentService.initialize(cmd(sale.getId(), "100.00", "ETB", key), owner, "default");
        assertThrows(ChapaPaymentException.class,
                () -> chapaPaymentService.initialize(cmd(sale.getId(), "50.00", "ETB", key), owner, "default"));
    }

    // 6. reusing a key with a different currency is rejected
    @Test
    void reuseKey_differentCurrency_rejected() {
        String key = "k1-cur-" + System.nanoTime();
        User owner = user("owner", "default", mainBranch, null);
        SaleOrder sale = sale(owner, mainBranch, "");
        chapaPaymentService.initialize(cmd(sale.getId(), "100.00", "ETB", key), owner, "default");
        // any non-ETB is rejected anyway; also key+params mismatch
        assertThrows(ChapaPaymentException.class,
                () -> chapaPaymentService.initialize(cmd(sale.getId(), "100.00", "USD", key), owner, "default"));
    }

    // 7. concurrent identical initialization -> no duplicates
    @Test
    void concurrentIdenticalKey_noDuplicateTransactions() throws Exception {
        User owner = user("owner", "default", mainBranch, null);
        SaleOrder sale = sale(owner, mainBranch, "");
        int threads = 6;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger created = new AtomicInteger();
        AtomicInteger dup = new AtomicInteger();
        try {
            Future<?>[] futures = new Future<?>[threads];
            for (int i = 0; i < threads; i++) {
                futures[i] = pool.submit(() -> {
                    try {
                        start.await();
                        ChapaInitializationResult r = chapaPaymentService.initialize(
                                cmd(sale.getId(), "10.00", "ETB", "concurrent-key"), owner, "default");
                        if (r.duplicate()) dup.incrementAndGet(); else created.incrementAndGet();
                    } catch (Exception e) { /* conflict path; still no duplicate */ }
                });
            }
            start.countDown();
            for (Future<?> f : futures) f.get(30, TimeUnit.SECONDS);
        } finally { pool.shutdownNow(); }
        long rows = chapaTransactionRepository.findByTenantIdAndIdempotencyKey("default", "concurrent-key").size();
        assertEquals(1, rows);              // exactly one transaction for the key
        assertEquals(1, created.get());     // exactly one thread created it
        assertEquals(threads - 1, dup.get()); // all others returned the duplicate-in-progress
    }

    // 8. unauthorized user never receives a checkout URL
    @Test
    void unauthorizedUser_neverGetsCheckoutUrl() {
        String key = "k1-authz-" + System.nanoTime();
        Warehouse tenantWarehouse = TenantContext.callAs("tenantA", () -> warehouseRepository.save(
                Warehouse.builder().name("Tenant-A-" + System.nanoTime()).build()));
        User owner = user("owner", "tenantA", tenantWarehouse, null);
        SaleOrder sale = TenantContext.callAs("tenantA", () -> sale(owner, tenantWarehouse, "A"));
        chapaPaymentService.initialize(cmd(sale.getId(), "100.00", "ETB", key), owner, "tenantA");
        User otherTenant = user("other", "tenantB", mainBranch, null);
        try {
            chapaPaymentService.initialize(cmd(sale.getId(), "100.00", "ETB", key), otherTenant, "tenantB");
            fail("should not return checkout URL");
        } catch (ChapaException e) {
            // no checkout URL leaked
        }
        // cross-tenant actor cannot even initialize
        assertThrows(ChapaException.class,
                () -> chapaPaymentService.initialize(cmd(sale.getId(), "100.00", "ETB", "fresh-key"), otherTenant, "tenantB"));
    }
}
