package com.inventory.backend.chapa;

import com.inventory.backend.model.Customer;
import com.inventory.backend.model.Payment;
import com.inventory.backend.model.Role;
import com.inventory.backend.model.SaleOrder;
import com.inventory.backend.model.User;
import com.inventory.backend.repository.PaymentRepository;
import com.inventory.backend.repository.SaleOrderRepository;
import com.inventory.backend.service.AuditLogService;
import com.inventory.backend.service.FinanceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Unit tests for the separate Chapa gateway refund lifecycle. */
class ChapaRefundServiceTest {

    private ChapaProperties properties;
    private ChapaClient chapaClient;
    private ChapaPaymentService chapaPaymentService;
    private ChapaTransactionRepository chapaTransactionRepository;
    private ChapaRefundRepository chapaRefundRepository;
    private SaleOrderRepository saleOrderRepository;
    private PaymentRepository paymentRepository;
    private FinanceService financeService;
    private AuditLogService auditLogService;
    private ChapaRefundService service;

    @BeforeEach
    void setUp() {
        properties = new ChapaProperties();
        properties.setEnabled(true);
        properties.setMode(ChapaProperties.MODE_SANDBOX);
        properties.setSecretKey(ChapaProperties.TEST_SECRET_KEY_PREFIX + "fake");
        properties.setWebhookSecret("webhook-secret");
        chapaClient = mock(ChapaClient.class);
        chapaPaymentService = mock(ChapaPaymentService.class);
        chapaTransactionRepository = mock(ChapaTransactionRepository.class);
        chapaRefundRepository = mock(ChapaRefundRepository.class);
        saleOrderRepository = mock(SaleOrderRepository.class);
        paymentRepository = mock(PaymentRepository.class);
        financeService = mock(FinanceService.class);
        auditLogService = mock(AuditLogService.class);
        service = new ChapaRefundService(properties, chapaClient, chapaPaymentService,
                chapaTransactionRepository, chapaRefundRepository, saleOrderRepository,
                paymentRepository, financeService, auditLogService, null);
    }

    private User approver() {
        User u = new User();
        u.setUsername("manager");
        u.setRole(Role.builder().name("MANAGER").permissions(Set.of()).build());
        return u;
    }

    private ChapaTransaction completedTx() {
        ChapaTransaction tx = new ChapaTransaction();
        tx.setId(10L);
        tx.setTxRef("SF-refund");
        tx.setSaleOrderId(1L);
        tx.setPaymentId(20L);
        tx.setAmount(new BigDecimal("100.00"));
        tx.setTenantId("default");
        tx.setStatus(ChapaTransaction.Status.COMPLETED);
        tx.setChapaReference("AP-original");
        return tx;
    }

    private SaleOrder approvedSale() {
        SaleOrder sale = new SaleOrder();
        sale.setId(1L);
        sale.setOrderNumber("SO-1");
        sale.setFinalAmount(new BigDecimal("100.00"));
        sale.setRefundStatus("APPROVED");
        sale.setCustomer(new Customer());
        return sale;
    }

    private void commonMocks() {
        when(chapaTransactionRepository.findByTxRef("SF-refund")).thenReturn(Optional.of(completedTx()));
        when(saleOrderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(approvedSale()));
        when(saleOrderRepository.findById(1L)).thenReturn(Optional.of(approvedSale()));
        when(paymentRepository.sumCompletedForSale(1L)).thenReturn(new BigDecimal("100.00"));
        when(chapaPaymentService.hasAuthority(any(), eq("SALE_REFUND_APPROVE"))).thenReturn(true);
        when(chapaRefundRepository.sumCompletedForPayment(20L)).thenReturn(BigDecimal.ZERO);
    }

    private ChapaRefundService.ChapaRefundCommand cmd(String amount) {
        return new ChapaRefundService.ChapaRefundCommand("SF-refund", new BigDecimal(amount), "reason", "refund-key-1");
    }

    @Test
    void initiate_requiresRefundApprovalAuthority() {
        commonMocks();
        when(chapaPaymentService.hasAuthority(any(), eq("SALE_REFUND_APPROVE"))).thenReturn(false);
        assertThrows(ChapaAccessDeniedException.class, () -> service.initiate(cmd("50"), approver(), "default"));
        verifyNoInteractions(chapaClient);
    }

    @Test
    void initiate_requiresExistingSaleRefundApproval() {
        commonMocks();
        SaleOrder unapproved = approvedSale();
        unapproved.setRefundStatus("PENDING");
        when(saleOrderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(unapproved));
        assertThrows(ChapaPaymentException.class, () -> service.initiate(cmd("50"), approver(), "default"));
        verifyNoInteractions(chapaClient);
    }

    @Test
    void initiate_rejectsOverRefund() {
        commonMocks();
        when(chapaRefundRepository.sumCompletedForPayment(20L)).thenReturn(new BigDecimal("90.00"));
        assertThrows(ChapaPaymentException.class, () -> service.initiate(cmd("20"), approver(), "default"));
        verifyNoInteractions(chapaClient);
    }

    @Test
    void initiate_crossTenantDenied() {
        commonMocks();
        assertThrows(ChapaAccessDeniedException.class, () -> service.initiate(cmd("50"), approver(), "tenantB"));
        verifyNoInteractions(chapaClient);
    }

    @Test
    void initiate_duplicateIdempotencyKey_returnsExisting() {
        commonMocks();
        ChapaRefund existing = new ChapaRefund();
        existing.setId(7L);
        existing.setTxRef("SF-refund");
        existing.setChapaTransactionId(10L);
        existing.setAmount(new BigDecimal("50.00"));
        existing.setCurrency("ETB");
        existing.setTenantId("default");
        existing.setStatus(ChapaRefund.Status.INITIATED);
        when(chapaRefundRepository.findByTenantIdAndIdempotencyKey("default", "refund-key-1"))
                .thenReturn(Optional.of(existing));

        ChapaRefundService.ChapaRefundResult result = service.initiate(cmd("50"), approver(), "default");
        assertTrue(result.alreadyProcessed());
        verifyNoInteractions(chapaClient);
    }

    @Test
    void verify_confirmedRefund_createsExactlyOneOutgoingPayment() {
        commonMocks();
        ChapaRefund refund = new ChapaRefund();
        refund.setId(7L);
        refund.setTxRef("SF-refund");
        refund.setTenantId("default");
        refund.setStatus(ChapaRefund.Status.INITIATED);
        refund.setChapaRefundId("RF-1");
        refund.setAmount(new BigDecimal("50.00"));
        refund.setCurrency("ETB");
        refund.setSaleOrderId(1L);
        refund.setPaymentId(20L);
        refund.setOriginalChapaReference("AP-original");
        when(chapaRefundRepository.findById(7L)).thenReturn(Optional.of(refund));
        when(chapaRefundRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(refund));
        when(chapaClient.verifyRefund("RF-1")).thenReturn(new ChapaRefundVerificationResponse("ok", "success",
                new ChapaRefundVerificationResponse.Data("50.00", "ETB", "RF-1", "AP-original", null,
                        "refunded", null, null)));
        Payment outgoing = new Payment();
        outgoing.setId(99L);
        when(financeService.recordRefund(eq(1L), any(), eq("CHAPA"), any())).thenReturn(outgoing);

        ChapaRefundService.ChapaRefundResult result = service.verifyAndSettle(7L, approver(), "default");
        assertTrue(result.message().contains("recorded"));
        assertEquals(ChapaRefund.Status.COMPLETED, refund.getStatus());
        assertEquals(99L, refund.getRefundPaymentId());
        verify(financeService, times(1)).recordRefund(eq(1L), any(), eq("CHAPA"), any());
    }

    @Test
    void verify_pendingStatus_noLedgerEntry() {
        commonMocks();
        ChapaRefund refund = new ChapaRefund();
        refund.setId(7L);
        refund.setTxRef("SF-refund");
        refund.setTenantId("default");
        refund.setStatus(ChapaRefund.Status.INITIATED);
        refund.setChapaRefundId("RF-1");
        refund.setAmount(new BigDecimal("50.00"));
        refund.setCurrency("ETB");
        refund.setSaleOrderId(1L);
        refund.setOriginalChapaReference("AP-original");
        when(chapaRefundRepository.findById(7L)).thenReturn(Optional.of(refund));
        when(chapaRefundRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(refund));
        when(chapaClient.verifyRefund("RF-1")).thenReturn(new ChapaRefundVerificationResponse("ok", "success",
                new ChapaRefundVerificationResponse.Data("50.00", "ETB", "RF-1", "AP-original", null,
                        "processing", null, null)));

        service.verifyAndSettle(7L, approver(), "default");
        verifyNoInteractions(financeService);
        assertEquals(ChapaRefund.Status.INITIATED, refund.getStatus());
    }
}
