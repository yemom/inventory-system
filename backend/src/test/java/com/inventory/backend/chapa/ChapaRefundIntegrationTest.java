package com.inventory.backend.chapa;

import com.inventory.backend.base.BaseIntegrationTest;
import com.inventory.backend.model.Customer;
import com.inventory.backend.model.Permission;
import com.inventory.backend.model.Role;
import com.inventory.backend.model.SaleOrder;
import com.inventory.backend.model.User;
import com.inventory.backend.model.UserStatus;
import com.inventory.backend.repository.CustomerRepository;
import com.inventory.backend.repository.PaymentRepository;
import com.inventory.backend.repository.PermissionRepository;
import com.inventory.backend.repository.RoleRepository;
import com.inventory.backend.repository.SaleOrderRepository;
import com.inventory.backend.repository.UserRepository;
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

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Real-database integration of the separate Chapa gateway refund lifecycle:
 * approval gate, idempotency, exactly-once outgoing ledger entry, tenant
 * isolation and failure handling.
 */
@SpringBootTest(properties = {
        "chapa.enabled=true", "chapa.mode=sandbox", "chapa.secret-key=CHASECK_TEST-fake",
        "chapa.callback-url=http://localhost:8081/api/v1/payments/chapa/callback",
        "chapa.return-url=http://localhost:3000/payments/chapa/return",
        "chapa.webhook-secret=test-webhook-secret"
})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_CLASS)
class ChapaRefundIntegrationTest extends BaseIntegrationTest {

    @MockBean ChapaClient chapaClient;
    @Autowired ChapaPaymentService chapaPaymentService;
    @Autowired ChapaRefundService chapaRefundService;
    @Autowired ChapaTransactionRepository chapaTransactionRepository;
    @Autowired ChapaRefundRepository chapaRefundRepository;
    @Autowired SaleOrderRepository saleOrderRepository;
    @Autowired PaymentRepository paymentRepository;
    @Autowired UserRepository userRepository;
    @Autowired RoleRepository roleRepository;
    @Autowired CustomerRepository customerRepository;
    @Autowired PermissionRepository permissionRepository;

    private User approver;
    private User cashier;
    private SaleOrder sale;

    @BeforeEach
    void setUp() {
        Role cashierRole = roleRepository.findByName("CASHIER").orElseGet(() ->
                roleRepository.save(Role.builder().name("CASHIER").permissions(Set.of()).build()));
        Permission approve = permissionRepository.findByName("SALE_REFUND_APPROVE")
                .orElseGet(() -> permissionRepository.save(Permission.builder().name("SALE_REFUND_APPROVE").build()));
        Role managerRole = roleRepository.findByName("TEST_APPROVER").orElseGet(() ->
                roleRepository.save(Role.builder().name("TEST_APPROVER").permissions(Set.of(approve)).build()));
        cashier = userRepository.save(User.builder()
                .username("rc-" + System.nanoTime()).firstName("C").lastName("C")
                .email("rc-" + System.nanoTime() + "@example.com").passwordHash("x")
                .role(cashierRole).status(UserStatus.ACTIVE).tenantId("default").build());
        approver = userRepository.save(User.builder()
                .username("rm-" + System.nanoTime()).firstName("M").lastName("M")
                .email("rm-" + System.nanoTime() + "@example.com").passwordHash("x")
                .role(managerRole).status(UserStatus.ACTIVE).tenantId("default").build());

        Customer customer = customerRepository.save(Customer.builder()
                .customerNumber("RC-" + System.nanoTime()).name("Test Customer")
                .email("customer@example.com").build());
        sale = saleOrderRepository.saveAndFlush(SaleOrder.builder()
                .orderNumber("SO-REF-" + System.nanoTime()).customerName("Test Customer").customer(customer)
                .totalAmount(new BigDecimal("100.00")).finalAmount(new BigDecimal("100.00"))
                .amountPaid(BigDecimal.ZERO).paymentStatus("UNPAID").status("PENDING")
                .createdBy(cashier).refundStatus("APPROVED").build());

        when(chapaClient.initializeTransaction(any())).thenReturn(new ChapaInitializeResponse("ok", "success",
                new ChapaInitializeResponse.Data("https://checkout.chapa.co/checkout/payment/x")));
    }

    private ChapaTransaction completedPayment() {
        ChapaInitializationResult init = chapaPaymentService.initialize(
                new ChapaPaymentService.ChapaInitializeCommand(sale.getId(), new BigDecimal("100.00"), "ETB",
                        null, null, null, null, "pay-key-" + System.nanoTime()), cashier, "default");
        when(chapaClient.verifyTransaction(init.txRef())).thenReturn(new ChapaVerifyResponse("ok", "success",
                new ChapaVerifyResponse.Data(null, null, null, "ETB", "100.00", null, "test", null, "API",
                        "success", "AP-original", init.txRef(), null, null)));
        chapaPaymentService.verifyAndSettle(init.txRef(), cashier, "cashier", "default", "test");
        return chapaTransactionRepository.findByTxRef(init.txRef()).orElseThrow();
    }

    private ChapaRefundService.ChapaRefundCommand refundCmd(String txRef, String amount, String key) {
        return new ChapaRefundService.ChapaRefundCommand(txRef, new BigDecimal(amount), "test refund", key);
    }

    @Test
    void fullRefund_confirmedOnce_createsExactlyOneOutgoingPayment() {
        ChapaTransaction tx = completedPayment();
        when(chapaClient.initiateRefund(any())).thenReturn(new ChapaRefundResponse("ok", "success",
                new ChapaRefundResponse.Data("RF-1", null, "initiated")));

        ChapaRefundService.ChapaRefundResult initiated = chapaRefundService.initiate(
                refundCmd(tx.getTxRef(), "50.00", "rf-key-1-" + System.nanoTime()), approver, "default");
        assertEquals(ChapaRefund.Status.INITIATED, initiated.status());
        assertNotNull(initiated.chapaRefundId());

        when(chapaClient.verifyRefund("RF-1")).thenReturn(new ChapaRefundVerificationResponse("ok", "success",
                new ChapaRefundVerificationResponse.Data("50.00", "ETB", "RF-1", "AP-original", null,
                        "refunded", null, null)));

        ChapaRefundService.ChapaRefundResult settled = chapaRefundService.verifyAndSettle(initiated.id(), approver, "default");
        assertFalse(settled.alreadyProcessed());
        assertNotNull(settled.refundPaymentId());

        // repeated verification is idempotent
        ChapaRefundService.ChapaRefundResult again = chapaRefundService.verifyAndSettle(initiated.id(), approver, "default");
        assertTrue(again.alreadyProcessed());
        verify(chapaClient, times(1)).verifyRefund("RF-1");

        long outgoing = paymentRepository.findBySaleOrderIdOrderByCreatedAtAsc(sale.getId()).stream()
                .filter(p -> "CHAPA".equals(p.getPaymentMethod())
                        && com.inventory.backend.model.Payment.DIRECTION_OUT.equals(p.getEffectiveDirection()))
                .count();
        assertEquals(1, outgoing, "exactly one outgoing CHAPA payment");
    }

    @Test
    void pendingRefund_noLedgerEntry_untilConfirmed() {
        ChapaTransaction tx = completedPayment();
        when(chapaClient.initiateRefund(any())).thenReturn(new ChapaRefundResponse("ok", "success",
                new ChapaRefundResponse.Data("RF-2", null, "initiated")));
        ChapaRefundService.ChapaRefundResult initiated = chapaRefundService.initiate(
                refundCmd(tx.getTxRef(), "20.00", "rf-key-2-" + System.nanoTime()), approver, "default");
        when(chapaClient.verifyRefund("RF-2")).thenReturn(new ChapaRefundVerificationResponse("ok", "success",
                new ChapaRefundVerificationResponse.Data("20.00", "ETB", "RF-2", "AP-original", null,
                        "processing", null, null)));
        chapaRefundService.verifyAndSettle(initiated.id(), approver, "default");
        assertEquals(0, paymentRepository.findBySaleOrderIdOrderByCreatedAtAsc(sale.getId()).stream()
                .filter(p -> "CHAPA".equals(p.getPaymentMethod())
                        && com.inventory.backend.model.Payment.DIRECTION_OUT.equals(p.getEffectiveDirection()))
                .count());
    }

    @Test
    void crossTenantRefundDenied() {
        ChapaTransaction tx = completedPayment();
        assertThrows(ChapaAccessDeniedException.class, () -> chapaRefundService.initiate(
                refundCmd(tx.getTxRef(), "20.00", "rf-key-3-" + System.nanoTime()), approver, "tenantB"));
    }

    @Test
    void overRefundRejected() {
        ChapaTransaction tx = completedPayment();
        when(chapaClient.initiateRefund(any())).thenReturn(new ChapaRefundResponse("ok", "success",
                new ChapaRefundResponse.Data("RF-4", null, "initiated")));
        chapaRefundService.initiate(refundCmd(tx.getTxRef(), "90.00", "rf-key-4-" + System.nanoTime()), approver, "default");
        when(chapaClient.verifyRefund("RF-4")).thenReturn(new ChapaRefundVerificationResponse("ok", "success",
                new ChapaRefundVerificationResponse.Data("90.00", "ETB", "RF-4", "AP-original", null,
                        "refunded", null, null)));
        chapaRefundService.verifyAndSettle(
                chapaRefundRepository.findAll().stream().filter(r -> "RF-4".equals(r.getChapaRefundId()))
                        .findFirst().orElseThrow().getId(), approver, "default");

        assertThrows(ChapaPaymentException.class, () -> chapaRefundService.initiate(
                refundCmd(tx.getTxRef(), "20.00", "rf-key-5-" + System.nanoTime()), approver, "default"));
    }
}
