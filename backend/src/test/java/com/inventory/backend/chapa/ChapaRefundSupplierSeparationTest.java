package com.inventory.backend.chapa;

import com.inventory.backend.base.BaseIntegrationTest;
import com.inventory.backend.model.Customer;
import com.inventory.backend.model.Payment;
import com.inventory.backend.model.PurchaseOrder;
import com.inventory.backend.model.Role;
import com.inventory.backend.model.SaleOrder;
import com.inventory.backend.model.User;
import com.inventory.backend.model.UserStatus;
import com.inventory.backend.repository.CustomerRepository;
import com.inventory.backend.repository.PaymentRepository;
import com.inventory.backend.repository.PurchaseOrderRepository;
import com.inventory.backend.repository.RoleRepository;
import com.inventory.backend.repository.SaleOrderRepository;
import com.inventory.backend.repository.UserRepository;
import com.inventory.backend.service.FinanceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Chapa is incoming customer checkout ONLY. Existing manual payment methods
 * still work; refunds (outgoing) and supplier payments (outgoing) remain
 * separate; Chapa hosted checkout is never used as a payout/refund API.
 */
class ChapaRefundSupplierSeparationTest extends BaseIntegrationTest {

    @Autowired FinanceService financeService;
    @Autowired SaleOrderRepository saleOrderRepository;
    @Autowired PaymentRepository paymentRepository;
    @Autowired CustomerRepository customerRepository;
    @Autowired PurchaseOrderRepository purchaseOrderRepository;
    @Autowired UserRepository userRepository;
    @Autowired RoleRepository roleRepository;

    private User cashier;
    private SaleOrder sale;

    @BeforeEach
    void setUp() {
        Role role = roleRepository.findByName("CASHIER").orElseGet(() ->
                roleRepository.save(Role.builder().name("CASHIER").permissions(Set.of()).build()));
        cashier = userRepository.save(User.builder()
                .username("sep-" + System.nanoTime()).firstName("S").lastName("C")
                .email("sep-" + System.nanoTime() + "@example.com").passwordHash("x").role(role)
                .status(UserStatus.ACTIVE).build());
        Customer customer = customerRepository.save(Customer.builder()
                .customerNumber("SEP-" + System.nanoTime()).name("Test Customer").email("customer@example.com").build());
        sale = saleOrderRepository.save(SaleOrder.builder()
                .orderNumber("SO-SEP-" + System.nanoTime()).customerName("Test Customer").customer(customer)
                .totalAmount(new BigDecimal("100.00")).finalAmount(new BigDecimal("100.00"))
                .amountPaid(BigDecimal.ZERO).paymentStatus("UNPAID").status("PENDING").createdBy(cashier).build());
    }

    @Test
    void manualPaymentMethods_stillWork_cashBankTransferMobileMoney() {
        for (String method : new String[]{"CASH", "BANK_TRANSFER", "MOBILE_MONEY", "CARD", "CHEQUE"}) {
            Payment p = financeService.recordSalePayment(sale.getId(), new BigDecimal("10.00"), method, null, null);
            assertEquals(method, p.getPaymentMethod());
            assertEquals(Payment.STATUS_COMPLETED, p.getStatus());
        }
        // manual + nothing else; no CHAPA entries created
        assertTrue(paymentRepository.findBySaleOrderIdOrderByCreatedAtAsc(sale.getId()).stream()
                .noneMatch(p -> "CHAPA".equals(p.getPaymentMethod())));
    }

    @Test
    void refund_isOutgoing_separateFromIncomingChapa() {
        // an incoming payment then a separate outgoing refund
        financeService.recordSalePayment(sale.getId(), new BigDecimal("100.00"), "CASH", null, null);
        Payment refund = financeService.recordRefund(sale.getId(), new BigDecimal("30.00"), "CASH", "test refund");
        assertEquals(Payment.DIRECTION_OUT, refund.getEffectiveDirection());
        assertEquals(Payment.PARTY_CUSTOMER, refund.getPartyType());
        assertNotEquals("CHAPA", refund.getPaymentMethod()); // not conflated with Chapa checkout
        // outgoing refund recorded separately; it is not an incoming customer payment
        long incoming = paymentRepository.findBySaleOrderIdOrderByCreatedAtAsc(sale.getId()).stream()
                .filter(Payment::isCompleted).filter(p -> Payment.DIRECTION_IN.equals(p.getEffectiveDirection())).count();
        assertEquals(1, incoming);
    }

    @Test
    void supplierPayment_separateFromCustomerChapa() {
        PurchaseOrder po = purchaseOrderRepository.save(PurchaseOrder.builder()
                .orderNumber("PO-SEP-" + System.nanoTime()).totalAmount(new BigDecimal("50.00"))
                .amountPaid(BigDecimal.ZERO).paymentStatus("UNPAID").status("RECEIVED").build());
        Payment supplier = financeService.recordSupplierPayment(po.getId(), new BigDecimal("50.00"), "BANK_TRANSFER", null, null);
        assertEquals(Payment.PARTY_SUPPLIER, supplier.getPartyType());
        assertEquals(Payment.DIRECTION_OUT, supplier.getEffectiveDirection());
        assertNotEquals("CHAPA", supplier.getPaymentMethod()); // Chapa checkout is NOT a supplier payout
        // customer sale unaffected
        assertEquals(0, paymentRepository.sumCompletedForSale(sale.getId()).compareTo(BigDecimal.ZERO));
    }
}
