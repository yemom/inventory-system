package com.inventory.backend.chapa;

import com.inventory.backend.base.BaseIntegrationTest;
import com.inventory.backend.model.Customer;
import com.inventory.backend.model.Payment;
import com.inventory.backend.model.Role;
import com.inventory.backend.model.SaleOrder;
import com.inventory.backend.model.User;
import com.inventory.backend.model.UserStatus;
import com.inventory.backend.repository.CustomerRepository;
import com.inventory.backend.repository.PaymentRepository;
import com.inventory.backend.repository.RoleRepository;
import com.inventory.backend.repository.SaleOrderRepository;
import com.inventory.backend.repository.UserRepository;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * Real concurrency against a real database: N simultaneous verification
 * requests for the same transaction must produce exactly one payment; N
 * simultaneous initializations must not collectively exceed outstanding.
 */
@SpringBootTest(properties = {
        "chapa.enabled=true",
        "chapa.mode=sandbox",
        "chapa.secret-key=CHASECK_TEST-fake-not-real",
        "chapa.callback-url=http://localhost:8081/api/v1/payments/chapa/callback",
        "chapa.return-url=http://localhost:3000/payments/chapa/return",
        "chapa.webhook-secret=test-webhook-secret"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ChapaConcurrencyIntegrationTest extends BaseIntegrationTest {

    @MockBean ChapaClient chapaClient;
    @Autowired ChapaPaymentService chapaPaymentService;
    @Autowired ChapaTransactionRepository chapaTransactionRepository;
    @Autowired SaleOrderRepository saleOrderRepository;
    @Autowired PaymentRepository paymentRepository;
    @Autowired CustomerRepository customerRepository;
    @Autowired UserRepository userRepository;
    @Autowired RoleRepository roleRepository;

    @Test
    void concurrentVerification_exactlyOnePayment() throws Exception {
        String suffix = String.valueOf(System.nanoTime());
        Role role = roleRepository.findByName("CASHIER").orElseGet(() ->
                roleRepository.save(Role.builder().name("CASHIER").permissions(Set.of()).build()));
        User cashier = userRepository.save(User.builder()
                .username("cc-" + suffix).firstName("C").lastName("C").email("cc-" + suffix + "@example.com")
                .passwordHash("x").role(role).status(UserStatus.ACTIVE).tenantId("default").build());
        Customer customer = customerRepository.save(Customer.builder()
                .customerNumber("CC-" + suffix).name("Test Customer").email("customer@example.com").build());
        SaleOrder sale = saleOrderRepository.save(SaleOrder.builder()
                .orderNumber("SO-CC-" + suffix).customerName("Test Customer").customer(customer)
                .totalAmount(new BigDecimal("100.00")).finalAmount(new BigDecimal("100.00"))
                .amountPaid(BigDecimal.ZERO).paymentStatus("UNPAID").status("PENDING").createdBy(cashier).build());

        when(chapaClient.initializeTransaction(any())).thenReturn(new ChapaInitializeResponse("ok", "success",
                new ChapaInitializeResponse.Data("https://checkout.chapa.co/checkout/payment/x")));
        ChapaInitializationResult init = chapaPaymentService.initialize(
                new ChapaPaymentService.ChapaInitializeCommand(sale.getId(), new BigDecimal("100.00"), "ETB",
                        null, null, null, null, null), cashier, "default");
        String txRef = init.txRef();

        ChapaVerifyResponse.Data data = new ChapaVerifyResponse.Data(
                "T", "C", "customer@example.com", "ETB", "100.00", null, "test", null, "API",
                "success", "AP-x", txRef, null, null);
        when(chapaClient.verifyTransaction(txRef)).thenReturn(new ChapaVerifyResponse("x", "success", data));

        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger verifiedCount = new AtomicInteger();
        AtomicInteger errorCount = new AtomicInteger();
        try {
            Future<?>[] futures = new Future<?>[threads];
            for (int i = 0; i < threads; i++) {
                futures[i] = pool.submit(() -> {
                    try {
                        start.await();
                        ChapaVerificationResult r = chapaPaymentService.verifyAndSettle(
                                txRef, null, "system", "default", "concurrent");
                        if (r.verified() && !r.alreadyProcessed()) verifiedCount.incrementAndGet();
                    } catch (Exception e) {
                        errorCount.incrementAndGet();
                    }
                });
            }
            start.countDown();
            for (Future<?> f : futures) f.get(30, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        // exactly one verification reported newly-verified...
        assertEquals(1, verifiedCount.get());
        // ...and exactly one payment exists in the ledger
        long completed = paymentRepository.findBySaleOrderIdOrderByCreatedAtAsc(sale.getId()).stream()
                .filter(Payment::isCompleted).count();
        assertEquals(1, completed);
        assertEquals(0, paymentRepository.sumCompletedForSale(sale.getId()).compareTo(new BigDecimal("100.00")));
        // sale paid exactly once
        assertEquals(0, saleOrderRepository.findById(sale.getId()).orElseThrow()
                .getAmountPaid().compareTo(new BigDecimal("100.00")));
    }

    @Test
    void concurrentInitialization_cannotCollectivelyExceedOutstanding() throws Exception {
        String suffix = String.valueOf(System.nanoTime());
        Role role = roleRepository.findByName("CASHIER").orElseGet(() ->
                roleRepository.save(Role.builder().name("CASHIER").permissions(Set.of()).build()));
        User cashier = userRepository.save(User.builder()
                .username("ci-" + suffix).firstName("C").lastName("I").email("ci-" + suffix + "@example.com")
                .passwordHash("x").role(role).status(UserStatus.ACTIVE).tenantId("default").build());
        Customer customer = customerRepository.save(Customer.builder()
                .customerNumber("CI-" + suffix).name("Test Customer").email("customer@example.com").build());
        SaleOrder sale = saleOrderRepository.save(SaleOrder.builder()
                .orderNumber("SO-CI-" + suffix).customerName("Test Customer").customer(customer)
                .totalAmount(new BigDecimal("100.00")).finalAmount(new BigDecimal("100.00"))
                .amountPaid(BigDecimal.ZERO).paymentStatus("UNPAID").status("PENDING").createdBy(cashier).build());

        when(chapaClient.initializeTransaction(any())).thenReturn(new ChapaInitializeResponse("ok", "success",
                new ChapaInitializeResponse.Data("https://checkout.chapa.co/checkout/payment/x")));

        int threads = 4; // each tries to reserve the FULL outstanding 100.00
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();
        try {
            Future<?>[] futures = new Future<?>[threads];
            for (int i = 0; i < threads; i++) {
                futures[i] = pool.submit(() -> {
                    try {
                        start.await();
                        chapaPaymentService.initialize(
                                new ChapaPaymentService.ChapaInitializeCommand(sale.getId(), new BigDecimal("100.00"),
                                        "ETB", null, null, null, null, null), cashier, "default");
                        success.incrementAndGet();
                    } catch (ChapaPaymentException e) {
                        rejected.incrementAndGet();
                    } catch (Exception e) {
                        rejected.incrementAndGet();
                    }
                });
            }
            start.countDown();
            for (Future<?> f : futures) f.get(30, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        // exactly one concurrent reservation for the full outstanding amount can win
        assertEquals(1, success.get());
        assertTrue(rejected.get() >= 1);
        // sum of pending reservations never exceeds outstanding
        BigDecimal pending = chapaTransactionRepository.sumPendingForSale(sale.getId(), java.time.LocalDateTime.now());
        assertTrue(pending.compareTo(new BigDecimal("100.00")) <= 0);
    }
}

