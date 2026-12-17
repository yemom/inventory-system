package com.inventory.backend.chapa;

import com.inventory.backend.model.SaleOrder;
import com.inventory.backend.model.User;
import com.inventory.backend.repository.PaymentRepository;
import com.inventory.backend.repository.SaleOrderRepository;
import com.inventory.backend.service.AuditLogService;
import com.inventory.backend.service.FinanceService;
import com.inventory.backend.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

/**
 * Separate, secure Chapa gateway refund lifecycle.
 *
 * <p>Incoming hosted checkout and outgoing refunds are different money flows.
 * This service uses Chapa's documented POST /v1/refund/{chapaReference} and
 * GET /v1/refund/{refId}/verify. It never touches the original captured
 * Payment row; a successful refund creates ONE new outgoing ledger payment,
 * only after Chapa confirms status {@code refunded}. Existing manual refund
 * approval ({@code SALE_REFUND_APPROVE} + {@code sale.refundStatus=APPROVED})
 * is preserved and required.
 */
@Service
public class ChapaRefundService {

    private static final Logger log = LoggerFactory.getLogger(ChapaRefundService.class);

    private final ChapaProperties properties;
    private final ChapaClient chapaClient;
    private final ChapaPaymentService chapaPaymentService;
    private final ChapaTransactionRepository chapaTransactionRepository;
    private final ChapaRefundRepository chapaRefundRepository;
    private final SaleOrderRepository saleOrderRepository;
    private final PaymentRepository paymentRepository;
    private final FinanceService financeService;
    private final AuditLogService auditLogService;
    private final TransactionTemplate transactionTemplate;

    public ChapaRefundService(ChapaProperties properties, ChapaClient chapaClient,
                              ChapaPaymentService chapaPaymentService,
                              ChapaTransactionRepository chapaTransactionRepository,
                              ChapaRefundRepository chapaRefundRepository,
                              SaleOrderRepository saleOrderRepository,
                              PaymentRepository paymentRepository,
                              FinanceService financeService,
                              AuditLogService auditLogService,
                              PlatformTransactionManager transactionManager) {
        this.properties = properties;
        this.chapaClient = chapaClient;
        this.chapaPaymentService = chapaPaymentService;
        this.chapaTransactionRepository = chapaTransactionRepository;
        this.chapaRefundRepository = chapaRefundRepository;
        this.saleOrderRepository = saleOrderRepository;
        this.paymentRepository = paymentRepository;
        this.financeService = financeService;
        this.auditLogService = auditLogService;
        this.transactionTemplate = transactionManager == null ? null : new TransactionTemplate(transactionManager);
    }

    public record ChapaRefundCommand(String txRef, BigDecimal amount, String reason, String idempotencyKey) {
    }

    public record ChapaRefundResult(Long id, String txRef, ChapaRefund.Status status, BigDecimal amount,
                                    String currency, String chapaRefundId, Long refundPaymentId,
                                    boolean alreadyProcessed, String message) {

        static ChapaRefundResult of(ChapaRefund r, boolean already, String message) {
            return new ChapaRefundResult(r.getId(), r.getTxRef(),
                    r.getStatus(), r.getAmount(), r.getCurrency(), r.getChapaRefundId(), r.getRefundPaymentId(),
                    already, message);
        }
    }

    /** Initiate a gateway refund. Short DB tx -> Chapa HTTP -> short DB tx. */
    public ChapaRefundResult initiate(ChapaRefundCommand command, User actor, String tenantId) {
        requireEnabled();
        if (command == null || command.txRef() == null || command.txRef().isBlank()) {
            throw new ChapaPaymentException("A transaction reference is required for a refund");
        }
        if (command.idempotencyKey() == null || command.idempotencyKey().isBlank()) {
            throw new ChapaPaymentException("A refund idempotency key is required");
        }
        BigDecimal amount = ChapaPaymentService.normalizedAmount(command.amount());
        String tenant = tenantId == null || tenantId.isBlank() ? "default" : tenantId;
        String key = command.idempotencyKey().trim();

        return TenantContext.callAs(tenant, () -> initiateInTenant(command, actor, tenant, amount, key));
    }

    private ChapaRefundResult initiateInTenant(ChapaRefundCommand command, User actor, String tenant,
                                                BigDecimal amount, String key) {
        RefundReservation reservation = inTx(() -> reserveRefund(command, amount, tenant, key, actor));
        if (reservation.duplicate() != null) {
            return reservation.duplicate();
        }

        ChapaRefundRequest request = new ChapaRefundRequest(
                reservation.originalChapaReference(),
                amount.setScale(2, RoundingMode.HALF_UP).toPlainString(),
                command.reason(), key);
        try {
            ChapaRefundResponse response = chapaClient.initiateRefund(request);
            inTxVoid(() -> {
                ChapaRefund r = chapaRefundRepository.findByIdForUpdate(reservation.refundId()).orElseThrow();
                r.setStatus(ChapaRefund.Status.INITIATED);
                r.setChapaRefundId(response.refId());
                r.setInitiatedAt(LocalDateTime.now());
                chapaRefundRepository.save(r);
                auditLogService.log(actor == null ? null : actor.getId(), actorName(actor),
                        "CHAPA_REFUND_INITIATED", "CHAPA_REFUND", String.valueOf(r.getId()),
                        "refund_id=" + response.refId() + " amount=" + amount.toPlainString());
            });
            log.info("chapa.refund recorded refund_id={}", response.refId());
            return inTx(() -> {
                ChapaRefund r = chapaRefundRepository.findById(reservation.refundId()).orElseThrow();
                return ChapaRefundResult.of(r, false, "Refund accepted by Chapa; awaiting confirmation");
            });
        } catch (ChapaApiException e) {
            inTxVoid(() -> failRefund(reservation.refundId(), e.getMessage(), ChapaRefund.Status.FAILED, actor));
            throw new ChapaPaymentException("Chapa rejected the refund; no refund recorded", e);
        } catch (ChapaVerificationUnavailableException e) {
            // ambiguous: provider may have created it; keep reservation, no auto-retry
            inTxVoid(() -> failRefund(reservation.refundId(), e.getMessage(), ChapaRefund.Status.AMBIGUOUS, actor));
            throw e;
        }
    }

    private RefundReservation reserveRefund(ChapaRefundCommand command, BigDecimal amount,
                                            String tenant, String key, User actor) {
        ChapaTransaction tx = chapaTransactionRepository.findByTxRef(command.txRef())
                .orElseThrow(() -> new ChapaTransactionNotFoundException("Unknown transaction reference"));
        if (!tenant.equals(tx.getTenantId())) {
            throw new ChapaAccessDeniedException("Transaction does not belong to this tenant");
        }
        if (tx.getStatus() != ChapaTransaction.Status.COMPLETED || tx.getPaymentId() == null) {
            throw new ChapaPaymentException("Only a verified, completed Chapa payment can be refunded");
        }
        SaleOrder sale = saleOrderRepository.findByIdForUpdate(tx.getSaleOrderId()).orElse(null);
        if (sale == null) {
            throw new ChapaTransactionNotFoundException("Sale not found for refund");
        }
        chapaPaymentService.requireSaleAccessible(actor, sale, tenant);
        // Authorization: only existing refund approvers may execute a gateway refund.
        if (actor == null || !chapaPaymentService.hasAuthority(actor, "SALE_REFUND_APPROVE")) {
            throw new ChapaAccessDeniedException("SALE_REFUND_APPROVE is required to execute a refund");
        }
        // Preserve the existing approval workflow: the sale must already be approved.
        if (!"APPROVED".equalsIgnoreCase(sale.getRefundStatus())) {
            throw new ChapaPaymentException("Refund must be requested and approved before gateway execution");
        }
        if (tx.getChapaReference() == null || tx.getChapaReference().isBlank()) {
            throw new ChapaPaymentException("The original Chapa payment reference is unavailable; cannot refund");
        }

        var existing = chapaRefundRepository.findByTenantIdAndIdempotencyKey(tenant, key);
        if (existing.isPresent()) {
            ChapaRefund r = existing.get();
            if (!r.getChapaTransactionId().equals(tx.getId()) || r.getAmount().compareTo(amount) != 0
                    || !r.getCurrency().equalsIgnoreCase(ChapaPaymentService.CURRENCY_ETB)) {
                throw new ChapaPaymentException("Refund idempotency key reused with different parameters");
            }
            return new RefundReservation(null, null, ChapaRefundResult.of(r, true, "Duplicate refund request"));
        }

        BigDecimal already = chapaRefundRepository.sumCompletedForPayment(tx.getPaymentId());
        BigDecimal captured = tx.getAmount();
        if (amount.compareTo(captured.subtract(already)) > 0) {
            throw new ChapaPaymentException("Refund exceeds the remaining captured amount");
        }

        ChapaRefund refund = new ChapaRefund();
        refund.setChapaTransactionId(tx.getId());
        refund.setTxRef(tx.getTxRef());
        refund.setPaymentId(tx.getPaymentId());
        refund.setSaleOrderId(sale.getId());
        if (sale.getCustomer() != null) refund.setCustomerId(sale.getCustomer().getId());
        refund.setTenantId(tenant);
        refund.setBranch(sale.getWarehouse() == null ? null : sale.getWarehouse().getName());
        refund.setAmount(amount);
        refund.setCurrency(ChapaPaymentService.CURRENCY_ETB);
        refund.setReason(command.reason());
        refund.setStatus(ChapaRefund.Status.REQUESTED);
        refund.setIdempotencyKey(key);
        refund.setOriginalChapaReference(tx.getChapaReference());
        refund.setActor(actorName(actor));
        try {
            ChapaRefund saved = chapaRefundRepository.saveAndFlush(refund);
            return new RefundReservation(saved.getId(), tx.getChapaReference(), null);
        } catch (DataIntegrityViolationException e) {
            var raced = chapaRefundRepository.findByTenantIdAndIdempotencyKey(tenant, key)
                    .orElseThrow(() -> new ChapaPaymentException("Concurrent refund conflict; retry", e));
            return new RefundReservation(null, null, ChapaRefundResult.of(raced, true, "Duplicate refund request"));
        }
    }

    private void failRefund(Long refundId, String reason, ChapaRefund.Status status, User actor) {
        chapaRefundRepository.findByIdForUpdate(refundId).ifPresent(r -> {
            r.setStatus(status);
            r.setFailureReason(ChapaPaymentService.sanitize(reason));
            chapaRefundRepository.save(r);
            auditLogService.log(actor == null ? null : actor.getId(), actorName(actor),
                    "CHAPA_REFUND_FAILED", "CHAPA_REFUND", String.valueOf(r.getId()),
                    "status=" + status + " reason=" + ChapaPaymentService.sanitize(reason));
        });
    }

    /** Verify a refund with Chapa and settle exactly one outgoing ledger payment. */
    public ChapaRefundResult verifyAndSettle(Long refundId, User actor, String tenantId) {
        requireEnabled();
        String tenant = tenantId == null || tenantId.isBlank() ? "default" : tenantId;
        return TenantContext.callAs(tenant, () -> verifyAndSettleInTenant(refundId, actor, tenant));
    }

    private ChapaRefundResult verifyAndSettleInTenant(Long refundId, User actor, String tenant) {
        ChapaRefund snapshot = inTx(() -> prepareVerification(refundId, tenant, actor));
        if (snapshot != null && snapshot.getStatus() != ChapaRefund.Status.INITIATED
                && snapshot.getStatus() != ChapaRefund.Status.AMBIGUOUS) {
            return ChapaRefundResult.of(snapshot, true, "Refund already " + snapshot.getStatus());
        }

        ChapaRefundVerificationResponse verification;
        try {
            verification = chapaClient.verifyRefund(snapshot.getChapaRefundId());
        } catch (ChapaVerificationUnavailableException e) {
            log.warn("chapa.refund verification unavailable refund={}", refundId);
            throw e;
        }

        ChapaRefundVerificationResponse.Data data = verification == null ? null : verification.data();
        String mismatch = null;
        if (data == null || !verification.apiSucceeded()) {
            mismatch = "Chapa did not return a successful refund verification";
        } else if (data.refId() == null || !data.refId().equals(snapshot.getChapaRefundId())) {
            mismatch = "Refund reference mismatch";
        } else if (data.amount() == null || !amountMatches(data.amount(), snapshot.getAmount())) {
            mismatch = "Refund amount mismatch";
        } else if (data.currency() == null || !snapshot.getCurrency().equalsIgnoreCase(data.currency().trim())) {
            mismatch = "Refund currency mismatch";
        } else if (data.paymentReference() != null && snapshot.getOriginalChapaReference() != null
                && !data.paymentReference().equalsIgnoreCase(snapshot.getOriginalChapaReference())) {
            mismatch = "Original payment reference mismatch";
        }
        if (mismatch != null) {
            final String reason = ChapaPaymentService.sanitize(mismatch);
            inTxVoid(() -> {
                ChapaRefund r = chapaRefundRepository.findByIdForUpdate(refundId).orElseThrow();
                r.setFailureReason(reason);
                chapaRefundRepository.save(r);
            });
            return ChapaRefundResult.of(snapshot, false, mismatch);
        }

        String chapaStatus = data.status() == null ? "" : data.status().trim().toLowerCase();
        if ("refunded".equals(chapaStatus)) {
            return inTx(() -> settle(refundId, actor));
        }
        if ("reversed".equals(chapaStatus)) {
            return inTx(() -> {
                ChapaRefund r = chapaRefundRepository.findByIdForUpdate(refundId).orElseThrow();
                r.setStatus(ChapaRefund.Status.REVERSED);
                r.setVerifiedAt(LocalDateTime.now());
                r.setFailureReason("Chapa reversed the refund");
                chapaRefundRepository.save(r);
                return ChapaRefundResult.of(r, false, "Refund reversed by Chapa; no ledger credit");
            });
        }
        // initiated / processing / unknown: no financial effect yet
        return inTx(() -> {
            ChapaRefund r = chapaRefundRepository.findByIdForUpdate(refundId).orElseThrow();
            r.setStatus(ChapaRefund.Status.INITIATED);
            r.setVerifiedAt(LocalDateTime.now());
            chapaRefundRepository.save(r);
            return ChapaRefundResult.of(r, false,
                    "Refund status '" + chapaStatus + "'; no payment recorded; safe retry");
        });
    }

    private ChapaRefund prepareVerification(Long refundId, String tenant, User actor) {
        ChapaRefund r = chapaRefundRepository.findById(refundId)
                .orElseThrow(() -> new ChapaTransactionNotFoundException("Refund not found"));
        if (!tenant.equals(r.getTenantId())) {
            throw new ChapaAccessDeniedException("Refund does not belong to this tenant");
        }
        if (actor != null) {
            SaleOrder sale = saleOrderRepository.findById(r.getSaleOrderId()).orElse(null);
            if (sale != null) chapaPaymentService.requireSaleAccessible(actor, sale, tenant);
        }
        if (r.getStatus() == ChapaRefund.Status.COMPLETED || r.getStatus() == ChapaRefund.Status.FAILED
                || r.getStatus() == ChapaRefund.Status.REVERSED) {
            return r; // terminal; caller short-circuits
        }
        if (r.getChapaRefundId() == null || r.getChapaRefundId().isBlank()) {
            throw new ChapaPaymentException("This refund was not accepted by Chapa; cannot verify");
        }
        ChapaRefund locked = chapaRefundRepository.findByIdForUpdate(refundId).orElseThrow();
        locked.setVerificationAttempts(locked.getVerificationAttempts() + 1);
        chapaRefundRepository.save(locked);
        return locked;
    }

    /** Exactly-once outgoing ledger entry, created only after Chapa confirms. */
    private ChapaRefundResult settle(Long refundId, User actor) {
        ChapaRefund r = chapaRefundRepository.findByIdForUpdate(refundId).orElseThrow();
        if (r.getStatus() == ChapaRefund.Status.COMPLETED && r.getRefundPaymentId() != null) {
            return ChapaRefundResult.of(r, true, "Refund already completed");
        }
        com.inventory.backend.model.Payment refundPayment = financeService.recordRefund(
                r.getSaleOrderId(), r.getAmount(), "CHAPA",
                "Chapa gateway refund " + r.getChapaRefundId() + " tx_ref=" + refundTxRef(r));
        r.setStatus(ChapaRefund.Status.COMPLETED);
        r.setRefundPaymentId(refundPayment.getId());
        r.setCompletedAt(LocalDateTime.now());
        r.setVerifiedAt(LocalDateTime.now());
        r.setFailureReason(null);
        chapaRefundRepository.save(r);
        auditLogService.log(actor == null ? null : actor.getId(), actorName(actor),
                "CHAPA_REFUND_COMPLETED", "CHAPA_REFUND", String.valueOf(r.getId()),
                "refund_id=" + r.getChapaRefundId() + " payment=" + refundPayment.getId()
                        + " amount=" + r.getAmount().toPlainString());
        return ChapaRefundResult.of(r, false, "Refund confirmed and recorded");
    }

    public ChapaRefundResult get(Long refundId, String tenantId) {
        String tenant = tenantId == null || tenantId.isBlank() ? "default" : tenantId;
        return TenantContext.callAs(tenant, () -> {
            ChapaRefund r = chapaRefundRepository.findById(refundId)
                    .orElseThrow(() -> new ChapaTransactionNotFoundException("Refund not found"));
            if (!tenant.equals(r.getTenantId())) {
                throw new ChapaAccessDeniedException("Refund does not belong to this tenant");
            }
            return ChapaRefundResult.of(r, false, "Refund status");
        });
    }

    private String refundTxRef(ChapaRefund r) {
        return chapaTransactionRepository.findById(r.getChapaTransactionId())
                .map(ChapaTransaction::getTxRef).orElse("");
    }

    private boolean amountMatches(String chapaAmount, BigDecimal expected) {
        try {
            return new BigDecimal(chapaAmount.trim()).setScale(2, RoundingMode.HALF_UP)
                    .compareTo(expected.setScale(2, RoundingMode.HALF_UP)) == 0;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private void requireEnabled() {
        if (!properties.isEnabled()) {
            throw new ChapaConfigurationException("Chapa is disabled");
        }
    }

    private static String actorName(User actor) {
        return actor == null ? "system" : actor.getUsername();
    }

    private <T> T inTx(java.util.function.Supplier<T> work) {
        if (transactionTemplate == null) return work.get();
        return transactionTemplate.execute(status -> work.get());
    }

    private void inTxVoid(Runnable work) {
        if (transactionTemplate == null) { work.run(); return; }
        transactionTemplate.executeWithoutResult(status -> work.run());
    }

    private record RefundReservation(Long refundId, String originalChapaReference, ChapaRefundResult duplicate) {
    }
}
