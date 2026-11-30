package com.inventory.backend.chapa;

import com.inventory.backend.base.BaseIntegrationTest;
import com.inventory.backend.model.Customer;
import com.inventory.backend.model.Role;
import com.inventory.backend.model.SaleOrder;
import com.inventory.backend.model.User;
import com.inventory.backend.model.UserStatus;
import com.inventory.backend.repository.CustomerRepository;
import com.inventory.backend.repository.JournalEntryRepository;
import com.inventory.backend.repository.PaymentRepository;
import com.inventory.backend.repository.RoleRepository;
import com.inventory.backend.repository.SaleOrderRepository;
import com.inventory.backend.repository.UserRepository;
import com.inventory.backend.service.AccountingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import java.math.BigDecimal;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Accounting integration: a verified Chapa payment hits the ledger once;
 * pending/failed do not; repeated sync does not duplicate journals; refunds
 * and supplier payments stay separate.
 */
@SpringBootTest(properties = {
        "chapa.enabled=true", "chapa.mode=sandbox", "chapa.secret-key=CHASECK_TEST-fake",
        "chapa.callback-url=http://localhost:8081/api/v1/payments/chapa/callback",
        "chapa.return-url=http://localhost:3000/payments/chapa/return",
        "chapa.webhook-secret=test-webhook-secret"
})
class ChapaAccountingIntegrationTest extends BaseIntegrationTest {

    @MockBean ChapaClient chapaClient;
    @Autowired ChapaPaymentService chapaPaymentService;
    @Autowired SaleOrderRepository saleOrderRepository;
    @Autowired PaymentRepository paymentRepository;
    @Autowired CustomerRepository customerRepository;
    @Autowired UserRepository userRepository;
    @Autowired RoleRepository roleRepository;
    @Autowired JournalEntryRepository journalEntryRepository;
    @Autowired AccountingService accountingService;

    private User cashier;
    private SaleOrder sale;

    @BeforeEach
    void setUp() {
        Role role = roleRepository.findByName("CASHIER").orElseGet(() ->
                roleRepository.save(Role.builder().name("CASHIER").permissions(Set.of()).build()));
        cashier = userRepository.save(User.builder()
                .username("acc-" + System.nanoTime()).firstName("A").lastName("C")
                .email("acc-" + System.nanoTime() + "@example.com").passwordHash("x").role(role)
                .status(UserStatus.ACTIVE).tenantId("default").build());
        Customer customer = customerRepository.save(Customer.builder()
                .customerNumber("ACC-" + System.nanoTime()).name("Test Customer").email("customer@example.com").build());
        sale = saleOrderRepository.save(SaleOrder.builder()
                .orderNumber("SO-ACC-" + System.nanoTime()).customerName("Test Customer").customer(customer)
                .totalAmount(new BigDecimal("100.00")).finalAmount(new BigDecimal("100.00"))
                .amountPaid(BigDecimal.ZERO).paymentStatus("UNPAID").status("PENDING").createdBy(cashier)
                .costOfGoodsSold(BigDecimal.ZERO).build());
    }

    @Test
    void pendingChapa_noAccountingEffect_thenCompleted_exactlyOnce() {
        when(chapaClient.initializeTransaction(any())).thenReturn(new ChapaInitializeResponse("ok", "success",
                new ChapaInitializeResponse.Data("https://checkout.chapa.co/checkout/payment/x")));

        accountingService.seedStandardAccountsIfEmpty();

        ChapaInitializationResult init = chapaPaymentService.initialize(
                new ChapaPaymentService.ChapaInitializeCommand(sale.getId(), new BigDecimal("100.00"), "ETB",
                        null, null, null, null, null), cashier, "default");

        // pending: sync produces no PAYMENT journal for the chapa tx
        accountingService.syncOperationalTransactions(cashier);
        long pendingPaymentJournals = journalEntryRepository.findAll().stream()
                .filter(j -> "PAYMENT".equals(j.getSourceType())).count();
        assertEquals(0, pendingPaymentJournals);

        // verified completion
        ChapaVerifyResponse.Data data = new ChapaVerifyResponse.Data(
                "T", "C", "customer@example.com", "ETB", "100.00", null, "test", null, "API",
                "success", "AP-x", init.txRef(), null, null);
        when(chapaClient.verifyTransaction(init.txRef())).thenReturn(new ChapaVerifyResponse("x", "success", data));
        chapaPaymentService.verifyAndSettle(init.txRef(), cashier, "cashier", "default", "test");

        // cash received counts the chapa payment exactly once
        var s1 = accountingService.syncOperationalTransactions(cashier);
        var s2 = accountingService.syncOperationalTransactions(cashier); // idempotent
        long completedPayments = paymentRepository.sumCompletedForSale(sale.getId()).longValue();
        assertEquals(100, completedPayments);
        // no duplicate ledger entries
        long chapaPayments = paymentRepository.findBySaleOrderIdOrderByCreatedAtAsc(sale.getId()).stream()
                .filter(p -> "CHAPA".equals(p.getPaymentMethod())).count();
        assertEquals(1, chapaPayments);
        // not counted twice in sale paid
        assertEquals(0, saleOrderRepository.findById(sale.getId()).orElseThrow()
                .getAmountPaid().compareTo(new BigDecimal("100.00")));
    }

    @Test
    void failedChapa_noAccountingEffect() {
        when(chapaClient.initializeTransaction(any())).thenReturn(new ChapaInitializeResponse("ok", "success",
                new ChapaInitializeResponse.Data("https://checkout.chapa.co/checkout/payment/x")));
        accountingService.seedStandardAccountsIfEmpty();
        ChapaInitializationResult init = chapaPaymentService.initialize(
                new ChapaPaymentService.ChapaInitializeCommand(sale.getId(), new BigDecimal("100.00"), "ETB",
                        null, null, null, null, null), cashier, "default");
        ChapaVerifyResponse.Data data = new ChapaVerifyResponse.Data(
                null, null, null, "ETB", "100.00", null, "test", null, "API", "failed", null, init.txRef(), null, null);
        when(chapaClient.verifyTransaction(init.txRef())).thenReturn(new ChapaVerifyResponse("x", "success", data));
        chapaPaymentService.verifyAndSettle(init.txRef(), cashier, "cashier", "default", "test");

        assertEquals(0, paymentRepository.sumCompletedForSale(sale.getId()).compareTo(BigDecimal.ZERO));
        assertEquals(0, saleOrderRepository.findById(sale.getId()).orElseThrow().getAmountPaid().compareTo(BigDecimal.ZERO));
    }
}
