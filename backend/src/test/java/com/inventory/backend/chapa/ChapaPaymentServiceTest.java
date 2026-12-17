package com.inventory.backend.chapa;

import com.inventory.backend.model.Customer;
import com.inventory.backend.model.Payment;
import com.inventory.backend.model.Permission;
import com.inventory.backend.model.Role;
import com.inventory.backend.model.SaleOrder;
import com.inventory.backend.model.User;
import com.inventory.backend.model.Warehouse;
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

/**
 * Unit tests for {@link ChapaPaymentService} validation, controlled state
 * machine, amount/currency matching, tenant/branch isolation, idempotent
 * duplicate handling, and exactly-once settlement. Chapa HTTP is mocked.
 */
class ChapaPaymentServiceTest {

    private ChapaProperties properties;
    private ChapaClient chapaClient;
    private ChapaTransactionRepository chapaTransactionRepository;
    private ChapaWebhookEventRepository chapaWebhookEventRepository;
    private SaleOrderRepository saleOrderRepository;
    private PaymentRepository paymentRepository;
    private FinanceService financeService;
    private AuditLogService auditLogService;
    private ChapaPaymentService service;

    @BeforeEach
    void setUp() {
        properties = new ChapaProperties();
        properties.setEnabled(true);
        properties.setMode(ChapaProperties.MODE_SANDBOX);
        properties.setSecretKey(ChapaProperties.TEST_SECRET_KEY_PREFIX + "fake");
        properties.setBaseUrl(ChapaProperties.OFFICIAL_BASE_URL);
        properties.setCallbackUrl("http://localhost:8081/api/v1/payments/chapa/callback");
        properties.setReturnUrl("http://localhost:3000/payments/chapa/return");
        properties.setWebhookSecret("test-webhook-secret");

        chapaClient = Mockito.mock(ChapaClient.class);
        chapaTransactionRepository = Mockito.mock(ChapaTransactionRepository.class);
        chapaWebhookEventRepository = Mockito.mock(ChapaWebhookEventRepository.class);
        saleOrderRepository = Mockito.mock(SaleOrderRepository.class);
        paymentRepository = Mockito.mock(PaymentRepository.class);
        financeService = Mockito.mock(FinanceService.class);
        auditLogService = Mockito.mock(AuditLogService.class);

        service = new ChapaPaymentService(properties, chapaClient, chapaTransactionRepository,
                chapaWebhookEventRepository, saleOrderRepository, paymentRepository, financeService, auditLogService, null);
    }

    /**
     * Regression: settlement must run inside a Spring transaction so the
     * CHAPA status update and the ledger payment commit atomically, and the
     * external Chapa HTTP call must run with NO transaction/lock held.
     */
    @Test
    void verify_phases_noTransactionDuringHttp_atomicSettlement() {
        var ptm = Mockito.mock(org.springframework.transaction.PlatformTransactionManager.class);
        // Simulate AbstractPlatformTransactionManager's synchronization lifecycle so
        // isSynchronizationActive() reflects a real Spring transaction.
        Mockito.when(ptm.getTransaction(Mockito.any())).thenAnswer(inv -> {
            if (!org.springframework.transaction.support.TransactionSynchronizationManager
                    .isSynchronizationActive()) {
                org.springframework.transaction.support.TransactionSynchronizationManager.initSynchronization();
            }
            return new org.springframework.transaction.support.SimpleTransactionStatus();
        });
        Mockito.doAnswer(inv -> {
            org.springframework.transaction.support.TransactionSynchronizationManager.clearSynchronization();
            return null;
        }).when(ptm).commit(Mockito.any());
        Mockito.doAnswer(inv -> {
            org.springframework.transaction.support.TransactionSynchronizationManager.clearSynchronization();
            return null;
        }).when(ptm).rollback(Mockito.any());
        ChapaPaymentService txService = new ChapaPaymentService(properties, chapaClient,
                chapaTransactionRepository, chapaWebhookEventRepository, saleOrderRepository,
                paymentRepository, financeService, auditLogService, ptm);

        ChapaTransaction tx = pendingTx("SF-tx", 1L, new BigDecimal("100.00"), "default");
        SaleOrder sale = sale("SO-1", new BigDecimal("100.00"), null);
        Mockito.when(chapaTransactionRepository.findByTxRef("SF-tx")).thenReturn(Optional.of(tx));
        Mockito.when(chapaTransactionRepository.findByTxRefForUpdate("SF-tx")).thenReturn(Optional.of(tx));
        Mockito.when(saleOrderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(sale));
        Mockito.when(paymentRepository.sumCompletedForSale(1L)).thenReturn(BigDecimal.ZERO,
                new BigDecimal("100.00"), new BigDecimal("100.00"));

        // Phase B: no transaction active while calling Chapa
        Mockito.when(chapaClient.verifyTransaction("SF-tx")).thenAnswer(inv -> {
            assertFalse(org.springframework.transaction.support.TransactionSynchronizationManager
                    .isSynchronizationActive(), "no DB transaction/lock during Chapa HTTP call");
            return successVerify("SF-tx", "100.00", "ETB", "success");
        });
        // Phase C: transaction active while recording the payment
        com.inventory.backend.model.Payment payment = new com.inventory.backend.model.Payment();
        payment.setId(55L);
        Mockito.when(financeService.recordSalePayment(Mockito.eq(1L), Mockito.any(), Mockito.any(),
                Mockito.any(), Mockito.any())).thenAnswer(inv -> {
                    assertTrue(org.springframework.transaction.support.TransactionSynchronizationManager
                            .isSynchronizationActive(), "settlement must be transactional");
                    return payment;
                });

        ChapaVerificationResult result = txService.verifyAndSettle("SF-tx", null, "system", "default", "test");
        assertTrue(result.verified());
        Mockito.verify(financeService, Mockito.times(1)).recordSalePayment(
                Mockito.eq(1L), Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any());
    }

    // ---------- amount validation ----------

    @Test
    void normalizedAmount_positiveAndScale() {
        assertEquals(new BigDecimal("100.00"), ChapaPaymentService.normalizedAmount(new BigDecimal("100")));
        assertEquals(new BigDecimal("0.01"), ChapaPaymentService.normalizedAmount(new BigDecimal("0.01")));
        assertEquals(new BigDecimal("100.10"), ChapaPaymentService.normalizedAmount(new BigDecimal("100.100")));
    }

    @Test
    void normalizedAmount_rejectsNullZeroNegativeAndExcessPrecision() {
        assertThrows(ChapaPaymentException.class, () -> ChapaPaymentService.normalizedAmount(null));
        assertThrows(ChapaPaymentException.class, () -> ChapaPaymentService.normalizedAmount(BigDecimal.ZERO));
        assertThrows(ChapaPaymentException.class, () -> ChapaPaymentService.normalizedAmount(new BigDecimal("-1")));
        assertThrows(ChapaPaymentException.class, () -> ChapaPaymentService.normalizedAmount(new BigDecimal("1.001")));
        assertThrows(ChapaPaymentException.class, () -> ChapaPaymentService.normalizedAmount(new BigDecimal("10000000000000")));
    }

    // ---------- transaction reference ----------

    @Test
    void generateTxRef_uniqueUnpredictable() {
        when(chapaTransactionRepository.existsByTxRef(anyString())).thenReturn(false);
        String a = service.generateTxRef();
        String b = service.generateTxRef();
        assertNotEquals(a, b);
        assertTrue(a.startsWith("SF-"));
        assertTrue(a.length() >= 32);
        assertTrue(a.substring(3).matches("[0-9a-f]+"));
    }

    @Test
    void generateTxRef_skipsCollision() {
        when(chapaTransactionRepository.existsByTxRef(anyString())).thenReturn(true, false);
        assertNotNull(service.generateTxRef());
        verify(chapaTransactionRepository, atLeast(2)).existsByTxRef(anyString());
    }

    // ---------- sanitization ----------

    @Test
    void sanitize_redactsSecrets() {
        String out = ChapaPaymentService.sanitize("failed Bearer CHASECK_TEST-secret123 secret=abc key: xyz");
        assertFalse(out.contains("CHASECK_TEST-secret123"));
        assertFalse(out.contains("secret123"));
        assertFalse(out.toLowerCase().contains("bearer chaseck"));
    }

    // ---------- webhook event key ----------

    @Test
    void webhookEventKey_deterministicAndDistinct() {
        ChapaWebhookPayload p = new ChapaWebhookPayload("charge.success", "API", null, null, null, null,
                "ETB", "100.00", null, "success", "test", "AP1", null, "SF-1", null, "t", "u");
        String k1 = ChapaPaymentService.webhookEventKey(p);
        String k2 = ChapaPaymentService.webhookEventKey(p);
        assertEquals(k1, k2);
        ChapaWebhookPayload p2 = new ChapaWebhookPayload("charge.success", "API", null, null, null, null,
                "ETB", "100.00", null, "success", "test", "AP1", null, "SF-DIFFERENT", null, "t", "u");
        assertNotEquals(k1, ChapaPaymentService.webhookEventKey(p2));
    }

    // ---------- tenant + branch ----------

    @Test
    void requireSaleAccessible_tenantMismatch_denied() {
        SaleOrder sale = sale("SO-1", new BigDecimal("100.00"), user("alice", "tenantA", null, null));
        ChapaAccessDeniedException e = assertThrows(ChapaAccessDeniedException.class,
                () -> service.requireSaleAccessible(user("bob", "tenantB", null, null), sale, "tenantB"));
        assertTrue(e.getMessage().contains("tenant"));
    }

    @Test
    void requireSaleAccessible_sameTenant_unrestrictedBranch_ok() {
        SaleOrder sale = sale("SO-1", new BigDecimal("100.00"), user("alice", "tenantA", null, null));
        assertDoesNotThrow(() -> service.requireSaleAccessible(user("bob", "tenantA", null, null), sale, "tenantA"));
    }

    @Test
    void requireSaleAccessible_branchMismatch_denied() {
        Warehouse main = new Warehouse();
        main.setId(1L);
        main.setName("Main Branch");
        SaleOrder sale = sale("SO-1", new BigDecimal("100.00"), user("alice", null, null, null));
        sale.setWarehouse(main);
        // actor restricted to a different branch
        User bob = user("bob", null, "Other Branch", null);
        ChapaAccessDeniedException e = assertThrows(ChapaAccessDeniedException.class,
                () -> service.requireSaleAccessible(bob, sale, "default"));
        assertTrue(e.getMessage().toLowerCase().contains("branch") || e.getMessage().toLowerCase().contains("warehouse"));
    }

    @Test
    void requireSaleAccessible_matchingBranch_ok() {
        Warehouse main = new Warehouse();
        main.setId(1L);
        main.setName("Main Branch");
        SaleOrder sale = sale("SO-1", new BigDecimal("100.00"), user("alice", null, null, null));
        sale.setWarehouse(main);
        assertDoesNotThrow(() -> service.requireSaleAccessible(user("bob", null, "main branch", null), sale, "default"));
    }

    @Test
    void requireSaleAccessible_nullActor_denied() {
        SaleOrder sale = sale("SO-1", new BigDecimal("100.00"), null);
        assertThrows(ChapaAccessDeniedException.class, () -> service.requireSaleAccessible(null, sale, "default"));
    }

    // ---------- disabled ----------

    @Test
    void initialize_chapaDisabled_rejected() {
        properties.setEnabled(false);
        assertThrows(ChapaConfigurationException.class,
                () -> service.initialize(new ChapaPaymentService.ChapaInitializeCommand(
                        1L, new BigDecimal("1"), "ETB", null, null, null, null, null),
                        user("bob", null, null, null), "default"));
    }

    // ---------- verify unknown txRef ----------

    @Test
    void verify_unknownTxRef_notFound() {
        when(chapaTransactionRepository.findByTxRef("nope")).thenReturn(Optional.empty());
        assertThrows(ChapaTransactionNotFoundException.class,
                () -> service.verifyAndSettle("nope", user("bob", null, null, null), "bob", "default", "test"));
    }

    // ---------- verify tenant isolation ----------

    @Test
    void verify_crossTenant_denied() {
        ChapaTransaction tx = pendingTx("SF-x", 1L, new BigDecimal("100.00"), "tenantA");
        when(chapaTransactionRepository.findByTxRef("SF-x")).thenReturn(Optional.of(tx));
        assertThrows(ChapaAccessDeniedException.class,
                () -> service.verifyAndSettle("SF-x", user("bob", "tenantB", null, null), "bob", "tenantB", "test"));
        verifyNoInteractions(chapaClient);
    }

    // ---------- already completed idempotency ----------

    @Test
    void verify_alreadyCompleted_noDoubleCredit_noChapaCall() {
        ChapaTransaction tx = pendingTx("SF-x", 1L, new BigDecimal("100.00"), "default");
        tx.setStatus(ChapaTransaction.Status.COMPLETED);
        tx.setPaymentId(99L);
        when(chapaTransactionRepository.findByTxRef("SF-x")).thenReturn(Optional.of(tx));
        when(chapaTransactionRepository.findByTxRefForUpdate("SF-x")).thenReturn(Optional.of(tx));
        when(paymentRepository.sumCompletedForSale(1L)).thenReturn(new BigDecimal("100.00"));
        when(saleOrderRepository.findById(1L)).thenReturn(Optional.of(sale("SO-1", new BigDecimal("100.00"), null)));

        ChapaVerificationResult result = service.verifyAndSettle("SF-x", user("bob", null, null, null), "bob", "default", "test");
        assertTrue(result.verified());
        assertTrue(result.alreadyProcessed());
        verifyNoInteractions(chapaClient);       // Chapa not called again
        verify(financeService, never()).recordSalePayment(any(), any(), any(), any(), any()); // no second payment
    }

    // ---------- verification unavailable preserves pending ----------

    @Test
    void verify_unavailable_preservesPending_noCredit() {
        ChapaTransaction tx = pendingTx("SF-x", 1L, new BigDecimal("100.00"), "default");
        SaleOrder sale = sale("SO-1", new BigDecimal("100.00"), null);
        when(chapaTransactionRepository.findByTxRef("SF-x")).thenReturn(Optional.of(tx));
        when(chapaTransactionRepository.findByTxRefForUpdate("SF-x")).thenReturn(Optional.of(tx));
        when(saleOrderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(sale));
        when(chapaClient.verifyTransaction("SF-x"))
                .thenThrow(new ChapaVerificationUnavailableException("down"));

        assertThrows(ChapaVerificationUnavailableException.class,
                () -> service.verifyAndSettle("SF-x", null, "system", "default", "test"));
        assertEquals(ChapaTransaction.Status.PENDING, tx.getStatus());
        verify(financeService, never()).recordSalePayment(any(), any(), any(), any(), any());
    }

    // ---------- verification mismatches never credit ----------

    @Test
    void verify_amountMismatch_noCredit() {
        assertMismatchNoCredit(successVerify("SF-x", "999.00", "ETB", "success"));
    }

    @Test
    void verify_currencyMismatch_noCredit() {
        assertMismatchNoCredit(successVerify("SF-x", "100.00", "USD", "success"));
    }

    @Test
    void verify_txRefMismatch_noCredit() {
        assertMismatchNoCredit(successVerify("SF-DIFFERENT", "100.00", "ETB", "success"));
    }

    @Test
    void verify_unknownStatus_noCredit() {
        // unknown status string -> UNKNOWN internal, never completed
        ChapaTransaction tx = pendingTx("SF-x", 1L, new BigDecimal("100.00"), "default");
        SaleOrder sale = sale("SO-1", new BigDecimal("100.00"), null);
        when(chapaTransactionRepository.findByTxRef("SF-x")).thenReturn(Optional.of(tx));
        when(chapaTransactionRepository.findByTxRefForUpdate("SF-x")).thenReturn(Optional.of(tx));
        when(saleOrderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(sale));
        when(chapaClient.verifyTransaction("SF-x")).thenReturn(successVerify("SF-x", "100.00", "ETB", "WEIRD_NEW_STATUS"));

        ChapaVerificationResult result = service.verifyAndSettle("SF-x", null, "system", "default", "test");
        assertFalse(result.verified());
        assertEquals(ChapaTransaction.Status.UNKNOWN, result.status());
        verify(financeService, never()).recordSalePayment(any(), any(), any(), any(), any());
    }

    @Test
    void verify_pendingStatus_noCredit_safeRetry() {
        ChapaTransaction tx = pendingTx("SF-x", 1L, new BigDecimal("100.00"), "default");
        SaleOrder sale = sale("SO-1", new BigDecimal("100.00"), null);
        when(chapaTransactionRepository.findByTxRef("SF-x")).thenReturn(Optional.of(tx));
        when(chapaTransactionRepository.findByTxRefForUpdate("SF-x")).thenReturn(Optional.of(tx));
        when(saleOrderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(sale));
        when(chapaClient.verifyTransaction("SF-x")).thenReturn(successVerify("SF-x", "100.00", "ETB", "pending"));

        ChapaVerificationResult result = service.verifyAndSettle("SF-x", null, "system", "default", "test");
        assertFalse(result.verified());
        assertEquals(ChapaTransaction.Status.PENDING, result.status());
        verify(financeService, never()).recordSalePayment(any(), any(), any(), any(), any());
    }

    @Test
    void verify_failedStatus_marksFailed_noCredit() {
        ChapaTransaction tx = pendingTx("SF-x", 1L, new BigDecimal("100.00"), "default");
        SaleOrder sale = sale("SO-1", new BigDecimal("100.00"), null);
        when(chapaTransactionRepository.findByTxRef("SF-x")).thenReturn(Optional.of(tx));
        when(chapaTransactionRepository.findByTxRefForUpdate("SF-x")).thenReturn(Optional.of(tx));
        when(saleOrderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(sale));
        when(chapaClient.verifyTransaction("SF-x")).thenReturn(successVerify("SF-x", "100.00", "ETB", "failed"));

        ChapaVerificationResult result = service.verifyAndSettle("SF-x", null, "system", "default", "test");
        assertFalse(result.verified());
        assertEquals(ChapaTransaction.Status.FAILED, result.status());
        verify(financeService, never()).recordSalePayment(any(), any(), any(), any(), any());
    }

    // ---------- successful verification: exactly once ----------

    @Test
    void verify_success_recordsExactlyOneChapaPayment() {
        ChapaTransaction tx = pendingTx("SF-x", 1L, new BigDecimal("100.00"), "default");
        SaleOrder sale = sale("SO-1", new BigDecimal("100.00"), null);
        when(chapaTransactionRepository.findByTxRef("SF-x")).thenReturn(Optional.of(tx));
        when(chapaTransactionRepository.findByTxRefForUpdate("SF-x")).thenReturn(Optional.of(tx));
        when(saleOrderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(sale));
        when(chapaClient.verifyTransaction("SF-x")).thenReturn(successVerify("SF-x", "100.00", "ETB", "success"));
        when(paymentRepository.sumCompletedForSale(1L)).thenReturn(BigDecimal.ZERO, new BigDecimal("100.00"), new BigDecimal("100.00"));

        Payment payment = new Payment();
        payment.setId(55L);
        when(financeService.recordSalePayment(eq(1L), eq(new BigDecimal("100.00")),
                eq(FinanceService.PAYMENT_METHOD_CHAPA), eq("SF-x"), any())).thenReturn(payment);

        ChapaVerificationResult result = service.verifyAndSettle("SF-x", null, "system", "default", "test");
        assertTrue(result.verified());
        assertEquals(ChapaTransaction.Status.COMPLETED, result.status());
        assertEquals(55L, result.paymentId());

        // exactly one incoming CHAPA payment with tx_ref as external reference
        verify(financeService, times(1)).recordSalePayment(
                eq(1L), eq(new BigDecimal("100.00")), eq(FinanceService.PAYMENT_METHOD_CHAPA), eq("SF-x"), any());
        verify(auditLogService).log(any(), any(), eq("CHAPA_PAYMENT_COMPLETED"), any(), any(), any());
    }

    // ---------- partial payment ----------

    @Test
    void verify_partialPayment_recordsPartial() {
        ChapaTransaction tx = pendingTx("SF-x", 1L, new BigDecimal("40.00"), "default");
        SaleOrder sale = sale("SO-1", new BigDecimal("100.00"), null);
        when(chapaTransactionRepository.findByTxRef("SF-x")).thenReturn(Optional.of(tx));
        when(chapaTransactionRepository.findByTxRefForUpdate("SF-x")).thenReturn(Optional.of(tx));
        when(saleOrderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(sale));
        when(chapaClient.verifyTransaction("SF-x")).thenReturn(successVerify("SF-x", "40.00", "ETB", "success"));
        when(paymentRepository.sumCompletedForSale(1L)).thenReturn(BigDecimal.ZERO, new BigDecimal("40.00"), new BigDecimal("40.00"));
        Payment payment = new Payment();
        payment.setId(1L);
        when(financeService.recordSalePayment(eq(1L), eq(new BigDecimal("40.00")), any(), any(), any())).thenReturn(payment);

        ChapaVerificationResult result = service.verifyAndSettle("SF-x", null, "system", "default", "test");
        assertTrue(result.verified());
        verify(financeService).recordSalePayment(eq(1L), eq(new BigDecimal("40.00")), any(), any(), any());
    }

    // ---------- concurrent settlement safety ----------

    @Test
    void settle_neverCreditsBeyondOutstanding() {
        ChapaTransaction tx = pendingTx("SF-x", 1L, new BigDecimal("100.00"), "default");
        SaleOrder sale = sale("SO-1", new BigDecimal("100.00"), null);
        when(chapaTransactionRepository.findByTxRef("SF-x")).thenReturn(Optional.of(tx));
        when(chapaTransactionRepository.findByTxRefForUpdate("SF-x")).thenReturn(Optional.of(tx));
        when(saleOrderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(sale));
        when(chapaClient.verifyTransaction("SF-x")).thenReturn(successVerify("SF-x", "100.00", "ETB", "success"));
        // outstanding recomputed under lock: a concurrent payment already consumed it
        when(paymentRepository.sumCompletedForSale(1L)).thenReturn(new BigDecimal("100.00"));

        ChapaVerificationResult result = service.verifyAndSettle("SF-x", null, "system", "default", "test");
        assertFalse(result.verified());
        verify(financeService, never()).recordSalePayment(any(), any(), any(), any(), any());
    }

    // ---------- phone-only walk-in & contact validation ----------

    @Test
    void initialize_phoneOnlyWalkIn_sendsNormalizedPhoneAndFallbackEmail() {
        SaleOrder walkInSale = sale("SO-WALKIN", new BigDecimal("115.00"), user("cashier", null, null, null));
        Customer walkIn = new Customer();
        walkIn.setId(8L);
        walkIn.setName("Walk-in Customer");
        walkInSale.setCustomer(walkIn);

        when(saleOrderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(walkInSale));
        when(paymentRepository.sumCompletedForSale(1L)).thenReturn(BigDecimal.ZERO);
        when(chapaTransactionRepository.sumPendingForSale(eq(1L), any())).thenReturn(BigDecimal.ZERO);
        when(chapaTransactionRepository.saveAndFlush(any(ChapaTransaction.class))).thenAnswer(inv -> {
            ChapaTransaction t = inv.getArgument(0);
            t.setId(91L);
            return t;
        });
        when(chapaTransactionRepository.findByTxRefForUpdate(anyString())).thenAnswer(inv -> {
            ChapaTransaction t = pendingTx(inv.getArgument(0), 1L, new BigDecimal("115.00"), "default");
            t.setId(91L);
            return Optional.of(t);
        });
        when(chapaClient.initializeTransaction(any())).thenReturn(new ChapaInitializeResponse(
                "ok", "success", new ChapaInitializeResponse.Data("https://checkout.chapa.co/checkout/payment/phone1")));

        ChapaInitializationResult result = service.initialize(
                new ChapaPaymentService.ChapaInitializeCommand(
                        1L, new BigDecimal("115.00"), "ETB", null, null, null, "0934046279", null),
                user("cashier", null, null, null), "default");

        assertEquals("https://checkout.chapa.co/checkout/payment/phone1", result.checkoutUrl());
        var captor = org.mockito.ArgumentCaptor.forClass(ChapaInitializeRequest.class);
        verify(chapaClient).initializeTransaction(captor.capture());
        assertEquals("0934046279", captor.getValue().phoneNumber());
        assertEquals("pos.0934046279@receipt.stockflow.et", captor.getValue().email());
    }

    @Test
    void initialize_phonePassedInEmailField_normalizesToPhoneNumber() {
        SaleOrder walkInSale = sale("SO-WALKIN2", new BigDecimal("115.00"), user("cashier", null, null, null));
        Customer walkIn = new Customer();
        walkIn.setId(8L);
        walkIn.setName("Walk-in Customer");
        walkInSale.setCustomer(walkIn);

        when(saleOrderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(walkInSale));
        when(paymentRepository.sumCompletedForSale(1L)).thenReturn(BigDecimal.ZERO);
        when(chapaTransactionRepository.sumPendingForSale(eq(1L), any())).thenReturn(BigDecimal.ZERO);
        when(chapaTransactionRepository.saveAndFlush(any(ChapaTransaction.class))).thenAnswer(inv -> {
            ChapaTransaction t = inv.getArgument(0);
            t.setId(92L);
            return t;
        });
        when(chapaTransactionRepository.findByTxRefForUpdate(anyString())).thenAnswer(inv -> {
            ChapaTransaction t = pendingTx(inv.getArgument(0), 1L, new BigDecimal("115.00"), "default");
            t.setId(92L);
            return Optional.of(t);
        });
        when(chapaClient.initializeTransaction(any())).thenReturn(new ChapaInitializeResponse(
                "ok", "success", new ChapaInitializeResponse.Data("https://checkout.chapa.co/checkout/payment/phone2")));

        service.initialize(
                new ChapaPaymentService.ChapaInitializeCommand(
                        1L, new BigDecimal("115.00"), "ETB", "0934046279", null, null, null, null),
                user("cashier", null, null, null), "default");

        var captor = org.mockito.ArgumentCaptor.forClass(ChapaInitializeRequest.class);
        verify(chapaClient).initializeTransaction(captor.capture());
        assertEquals("0934046279", captor.getValue().phoneNumber());
        assertEquals("pos.0934046279@receipt.stockflow.et", captor.getValue().email());
    }

    @Test
    void initialize_missingPhoneAndEmail_rejectedAsValidationError() {
        SaleOrder walkInSale = sale("SO-NOCONTACT", new BigDecimal("115.00"), user("cashier", null, null, null));
        Customer walkIn = new Customer();
        walkIn.setId(8L);
        walkIn.setName("Walk-in Customer");
        walkInSale.setCustomer(walkIn);

        when(saleOrderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(walkInSale));
        when(paymentRepository.sumCompletedForSale(1L)).thenReturn(BigDecimal.ZERO);
        when(chapaTransactionRepository.sumPendingForSale(eq(1L), any())).thenReturn(BigDecimal.ZERO);

        assertThrows(ChapaPaymentException.class, () -> service.initialize(
                new ChapaPaymentService.ChapaInitializeCommand(
                        1L, new BigDecimal("115.00"), "ETB", null, null, null, null, null),
                user("cashier", null, null, null), "default"));
        verifyNoInteractions(chapaClient);
    }

    // ---------- helpers ----------

    private void assertMismatchNoCredit(ChapaVerifyResponse verification) {
        ChapaTransaction tx = pendingTx("SF-x", 1L, new BigDecimal("100.00"), "default");
        SaleOrder sale = sale("SO-1", new BigDecimal("100.00"), null);
        when(chapaTransactionRepository.findByTxRef("SF-x")).thenReturn(Optional.of(tx));
        when(chapaTransactionRepository.findByTxRefForUpdate("SF-x")).thenReturn(Optional.of(tx));
        when(saleOrderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(sale));
        when(chapaClient.verifyTransaction("SF-x")).thenReturn(verification);

        ChapaVerificationResult result = service.verifyAndSettle("SF-x", null, "system", "default", "test");
        assertFalse(result.verified());
        assertNotEquals(ChapaTransaction.Status.COMPLETED, result.status());
        verify(financeService, never()).recordSalePayment(any(), any(), any(), any(), any());
    }

    private ChapaVerifyResponse successVerify(String txRef, String amount, String currency, String status) {
        ChapaVerifyResponse.Data data = new ChapaVerifyResponse.Data(
                "Test", "Customer", "customer@example.com", currency, amount, "0.00",
                "test", "telebirr", "API", status, "AP123", txRef, null, null);
        return new ChapaVerifyResponse("Payment details", "success", data);
    }

    private ChapaTransaction pendingTx(String txRef, Long saleId, BigDecimal amount, String tenant) {
        ChapaTransaction tx = new ChapaTransaction();
        tx.setId(10L);
        tx.setTxRef(txRef);
        tx.setSaleOrderId(saleId);
        tx.setAmount(amount);
        tx.setCurrency("ETB");
        tx.setTenantId(tenant);
        tx.setStatus(ChapaTransaction.Status.PENDING);
        return tx;
    }

    private SaleOrder sale(String orderNumber, BigDecimal finalAmount, User createdBy) {
        SaleOrder sale = new SaleOrder();
        sale.setId(1L);
        sale.setOrderNumber(orderNumber);
        sale.setFinalAmount(finalAmount);
        sale.setAmountPaid(BigDecimal.ZERO);
        sale.setPaymentStatus("UNPAID");
        sale.setCreatedBy(createdBy);
        sale.setCustomer(customer());
        return sale;
    }

    private Customer customer() {
        Customer c = new Customer();
        c.setId(5L);
        c.setName("Test Customer");
        c.setEmail("customer@example.com");
        c.setPhone("0912345678");
        return c;
    }

    private User user(String username, String tenant, String branch, String warehouse) {
        User u = new User();
        u.setUsername(username);
        u.setTenantId(tenant);
        u.setBranch(branch);
        u.setWarehouse(warehouse);
        u.setRole(Role.builder().name("CASHIER").permissions(Set.of(new Permission())).build());
        return u;
    }
}
