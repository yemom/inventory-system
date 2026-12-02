package com.inventory.backend.chapa;

import com.inventory.backend.model.Customer;
import com.inventory.backend.model.SaleOrder;
import com.inventory.backend.model.User;
import com.inventory.backend.model.Warehouse;
import com.inventory.backend.repository.PaymentRepository;
import com.inventory.backend.repository.SaleOrderRepository;
import com.inventory.backend.service.AuditLogService;
import com.inventory.backend.service.FinanceService;
import com.inventory.backend.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;

/**
 * Orchestrates the Chapa sandbox payment lifecycle on top of StockFlow's
 * existing payment ledger. No parallel payment service, no parallel ledger:
 * a verified Chapa success becomes exactly one {@code Payment} (method CHAPA)
 * through the existing {@link FinanceService}, with sale balance recomputed
 * from authoritative completed payments.
 *
 * <p>Initialization never marks anything completed. Only server-side
 * verification against Chapa's official verification API can move a
 * transaction {@code PENDING -> COMPLETED}, atomically, once.
 */
@Service
public class ChapaPaymentService {

    private static final Logger log = LoggerFactory.getLogger(ChapaPaymentService.class);

    public static final String CURRENCY_ETB = ChapaProperties.CURRENCY_ETB;
    public static final BigDecimal MAX_AMOUNT = new BigDecimal("9999999999999.99");

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final ChapaProperties properties;
    private final ChapaClient chapaClient;
    private final ChapaTransactionRepository chapaTransactionRepository;
    private final ChapaWebhookEventRepository chapaWebhookEventRepository;
    private final SaleOrderRepository saleOrderRepository;
    private final PaymentRepository paymentRepository;
    private final FinanceService financeService;
    private final AuditLogService auditLogService;
    private final TransactionTemplate transactionTemplate;

    public ChapaPaymentService(ChapaProperties properties,
                               ChapaClient chapaClient,
                               ChapaTransactionRepository chapaTransactionRepository,
                               ChapaWebhookEventRepository chapaWebhookEventRepository,
                               SaleOrderRepository saleOrderRepository,
                               PaymentRepository paymentRepository,
                               FinanceService financeService,
                               AuditLogService auditLogService,
                               PlatformTransactionManager transactionManager) {
        // Non-Spring unit tests pass null; inTx/inTxVoid then run work directly.
        this.transactionTemplate = transactionManager == null
                ? null : new TransactionTemplate(transactionManager);
        this.properties = properties;
        this.chapaClient = chapaClient;
        this.chapaTransactionRepository = chapaTransactionRepository;
        this.chapaWebhookEventRepository = chapaWebhookEventRepository;
        this.saleOrderRepository = saleOrderRepository;
        this.paymentRepository = paymentRepository;
        this.financeService = financeService;
        this.auditLogService = auditLogService;
    }

    // ------------------------------------------------------------------
    // Initialization
    // ------------------------------------------------------------------

    /**
     * Creates a local PENDING transaction and asks Chapa for hosted checkout.
     *
     * <h3>Phased transactions - no DB locks across external HTTP</h3>
     * <ol>
     *   <li><b>Phase 1 (short DB tx):</b> authorize + idempotency check +
     *       lock sale + verify tenant/branch + recompute outstanding (incl.
     *       pending reservations) + create PENDING reservation. Commit. Release lock.</li>
     *   <li><b>Phase 2 (no DB tx/lock):</b> call Chapa. Single attempt; no
     *       automatic retry.</li>
     *   <li><b>Phase 3 (short DB tx):</b> re-lock; record outcome. Never
     *       leaves a misleading completed record.</li>
     * </ol>
     *
     * <h3>Idempotency + authorization (fixed)</h3>
     * The idempotency key is <b>not</b> authorization. On a duplicate key:
     * authenticate + re-authorize (tenant + branch + sale access), re-verify
     * <b>saleId, amount, currency</b> match the original request, and only then
     * return the existing active checkout. Never disclose transaction existence
     * or checkout URLs across tenants/branches; scope is tenant+sale+key.
     * DB-enforced uniqueness backstops concurrent identical requests.
     */
    public ChapaInitializationResult initialize(ChapaInitializeCommand command, User actor, String tenantId) {
        requireEnabled();
        validateCommand(command);

        String tenant = tenantId == null || tenantId.isBlank() ? "default" : tenantId;
        return TenantContext.callAs(tenant, () -> initializeInTenant(command, actor, tenant));
    }

    private ChapaInitializationResult initializeInTenant(ChapaInitializeCommand command, User actor, String tenant) {
        BigDecimal amount = normalizedAmount(command.amount());
        String currency = command.currency() == null || command.currency().isBlank()
                ? CURRENCY_ETB : command.currency().trim().toUpperCase();
        if (!CURRENCY_ETB.equals(currency)) {
            throw new ChapaPaymentException("Only ETB is supported for Chapa in this flow (got " + currency + ")");
        }
        String key = command.idempotencyKey() == null || command.idempotencyKey().isBlank()
                ? null : command.idempotencyKey().trim();

        // ============ PHASE 1: short DB tx, no external HTTP ============
        Reservation reservation = inTx(() -> reserveSlot(command, actor, tenant, amount, currency, key));
        if (reservation.duplicateResult() != null) {
            return reservation.duplicateResult();   // already authorized + param-matched in reserveSlot
        }

        // ============ PHASE 2: no DB tx / no locks held - call Chapa ============
        String txRef = reservation.txRef();
        ChapaInitializeRequest chapaRequest = new ChapaInitializeRequest(
                amount.setScale(2, RoundingMode.HALF_UP).toPlainString(),
                currency,
                reservation.email(), reservation.firstName(), reservation.lastName(), reservation.phone(),
                txRef, callbackUrlFor(txRef), returnUrlFor(txRef),
                new ChapaInitializeRequest.Customization(
                        "StockFlow " + reservation.saleOrderNumber(),
                        "Payment for sale " + reservation.saleOrderNumber()));
        try {
            ChapaInitializeResponse response = chapaClient.initializeTransaction(chapaRequest);
            String checkoutUrl = response.checkoutUrl();
            // strict checkout-URL validation (already in ChapaRestClient; defense in depth)
            if (!ChapaCheckoutUrlValidator.isSafeCheckoutUrl(
                    checkoutUrl, ChapaCheckoutUrlValidator.trustedHosts(properties.getCheckoutTrustedHosts()))) {
                // provider answered but checkout can't be trusted; provider outcome ambiguous -> keep reservation
                throw new ChapaInitializationException("Chapa returned an unsafe checkout URL", null, true);
            }
            // ============ PHASE 3a: short DB tx - record success ============
            inTxVoid(() -> recordInitializationSuccess(txRef, checkoutUrl, reservation));
            return new ChapaInitializationResult(txRef, checkoutUrl, reservation.saleOrderId(),
                    ChapaTransaction.Status.PENDING.name(),
                    amount.setScale(2, RoundingMode.HALF_UP).toPlainString(), currency, false);
        } catch (ChapaApiException e) {
            // EXPLICIT provider rejection (4xx, or explicit no-transaction). No provider tx; release reservation.
            inTxVoid(() -> recordInitializationRejected(txRef, reservation, e.getMessage()));
            throw new ChapaInitializationException("Chapa initialization rejected; no payment was recorded", e, false);
        } catch (ChapaInitializationException e) {
            if (e.isAmbiguous()) {
                // ============ PHASE 3b: short DB tx - AMBIGUOUS timeout ============
                // provider may have created it; DO NOT mark failed; KEEP reservation; no auto retry
                inTxVoid(() -> recordInitializationAmbiguous(txRef, reservation, e.getMessage()));
                throw e;
            }
            inTxVoid(() -> recordInitializationRejected(txRef, reservation, e.getMessage()));
            throw e;
        } catch (ChapaException e) {
            // configuration etc; reservation not created successfully... conservative: ambiguous keep
            inTxVoid(() -> recordInitializationAmbiguous(txRef, reservation, e.getMessage()));
            throw new ChapaInitializationException("Chapa initialization failed; no payment was recorded", e, true);
        }
    }

    // ------------------------------------------------------------------
    // Phase 1: reserve slot (short transaction)
    // ------------------------------------------------------------------

    private Reservation reserveSlot(ChapaInitializeCommand command, User actor, String tenant,
                                    BigDecimal amount, String currency, String key) {
        // ---- sale existence + tenant + branch + ownership, locked ----
        SaleOrder sale = saleOrderRepository.findByIdForUpdate(command.saleOrderId())
                .orElseThrow(() -> new ChapaTransactionNotFoundException(
                        "Sale not found: id=" + command.saleOrderId()));
        requireSaleAccessible(actor, sale, tenant);   // ALWAYS, including idempotent duplicates
        assertSalePayable(sale);

        // ---- IDEMPOTENCY, checked AFTER authorization ----
        if (key != null) {
            java.util.List<ChapaTransaction> matches = chapaTransactionRepository
                    .findByTenantIdAndIdempotencyKey(tenant, key);
            for (ChapaTransaction t : matches) {
                // key reuse with DIFFERENT params is rejected
                if (t.getInitAmountSnapshot() != null && t.getInitAmountSnapshot().compareTo(amount) != 0) {
                    throw new ChapaPaymentException("Idempotency key reused with a different amount");
                }
                if (t.getCurrency() != null && !t.getCurrency().equalsIgnoreCase(currency)) {
                    throw new ChapaPaymentException("Idempotency key reused with a different currency");
                }
                if (!t.getSaleOrderId().equals(sale.getId())) {
                    // key reuse with a DIFFERENT sale is rejected; never disclose other transactions
                    throw new ChapaPaymentException("Idempotency key reused with a different sale");
                }
                if (t.getStatus() == ChapaTransaction.Status.PENDING) {
                    // An active pending checkout already exists for this key+sale+params.
                    // Return it (duplicate-in-progress) instead of creating a second row.
                    return Reservation.duplicate(new ChapaInitializationResult(t.getTxRef(), t.getCheckoutUrl(),
                            String.valueOf(t.getSaleOrderId()), t.getStatus().name(),
                            t.getAmount().toPlainString(), t.getCurrency(), true));
                }
                // terminal FAILED/CANCELLED/EXPIRED or failed-init: NOT blocked; fall through
                // to a NEW attempt. Key reuse after terminal is safe (fresh tx_ref).
            }
        }

        // ---- amount + currency + outstanding, recomputed under the sale lock ----
        BigDecimal invoiceTotal = nz(sale.getFinalAmount());
        BigDecimal completed = nz(paymentRepository.sumCompletedForSale(sale.getId()));
        BigDecimal outstanding = invoiceTotal.subtract(completed);
        if (amount.compareTo(outstanding) > 0) {
            throw new ChapaPaymentException(String.format(
                    "Payment of %s exceeds outstanding balance %s on %s",
                    amount.toPlainString(), outstanding.toPlainString(), sale.getOrderNumber()));
        }
        BigDecimal pendingReserved = nz(chapaTransactionRepository.sumPendingForSale(sale.getId(), LocalDateTime.now()));
        if (amount.compareTo(outstanding.subtract(pendingReserved)) > 0) {
            throw new ChapaPaymentException(String.format(
                    "Payment of %s exceeds available balance %s on %s (%s reserved by a pending Chapa checkout)",
                    amount.toPlainString(), outstanding.subtract(pendingReserved).toPlainString(),
                    sale.getOrderNumber(), pendingReserved.toPlainString()));
        }

        // ---- customer details (database first; request may supplement) ----
        Customer customer = sale.getCustomer();
        String email = firstNonBlank(command.customerEmail(), customer == null ? null : customer.getEmail());
        if (email == null) {
            throw new ChapaPaymentException(
                    "Customer email is required for Chapa; provide customerEmail or set it on the customer");
        }
        String[] name = splitName(customer == null ? sale.getCustomerName() : customer.getName());
        String firstName = firstNonBlank(command.firstName(), name[0]);
        String lastName = firstNonBlank(command.lastName(), name[1]);
        if (firstName == null || lastName == null) {
            throw new ChapaPaymentException("Customer first name and last name are required for Chapa");
        }
        String phone = firstNonBlank(command.phoneNumber(), customer == null ? null : customer.getPhone());

        // ---- server-generated unique, unpredictable transaction reference ----
        String txRef = generateTxRef();
        String actorName = actorName(actor);
        String branch = sale.getWarehouse() == null ? null : sale.getWarehouse().getName();

        ChapaTransaction tx = new ChapaTransaction();
        tx.setTxRef(txRef);
        tx.setProvider("CHAPA");
        tx.setStatus(ChapaTransaction.Status.PENDING);
        tx.setSaleOrderId(sale.getId());
        tx.setSaleOrderNumber(sale.getOrderNumber());
        tx.setCustomerId(customer == null ? null : customer.getId());
        tx.setTenantId(tenant);
        tx.setBranch(branch);
        tx.setAmount(amount);
        tx.setCurrency(currency);
        tx.setInitAmountSnapshot(amount);
        tx.setMode(properties.effectiveMode());
        tx.setActor(actorName);
        tx.setIdempotencyKey(key);
        tx.setWebhookStatus(ChapaTransactionStatus.NOT_RECEIVED);
        // reservation expiry: abandoned initializations can be reclaimed; ambiguous ones are not released
        tx.setReservationExpiresAt(LocalDateTime.now().plusMinutes(RESERVATION_TTL_MINUTES));

        // Persist PENDING BEFORE calling Chapa; DB uniqueness backstops concurrent duplicates.
        ChapaTransaction saved;
        try {
            saved = chapaTransactionRepository.saveAndFlush(tx);
        } catch (DataIntegrityViolationException e) {
            // concurrent identical request raced in; re-read + re-authorize + return existing
            return recoverConcurrentDuplicate(tenant, sale.getId(), key, amount, currency, sale, actor);
        }

        return new Reservation(txRef, sale.getOrderNumber(), String.valueOf(sale.getId()),
                email, firstName, lastName, normalizePhone(phone), saved.getId(), actor, actorName);
    }

    private Reservation recoverConcurrentDuplicate(String tenant, Long saleId, String key, BigDecimal amount,
                                                   String currency, SaleOrder sale, User actor) {
        // re-authorize again (still no checkout disclosure across tenant/branch)
        requireSaleAccessible(actor, sale, tenant);
        if (key != null) {
            var active = chapaTransactionRepository.findByTenantIdAndSaleOrderIdAndIdempotencyKeyAndStatus(
                    tenant, saleId, key, ChapaTransaction.Status.PENDING);
            if (active.isPresent()) {
                ChapaTransaction t = active.get();
                if (t.getInitAmountSnapshot() != null && t.getInitAmountSnapshot().compareTo(amount) != 0) {
                    throw new ChapaPaymentException("Idempotency key reused with a different amount");
                }
                if (!t.getCurrency().equalsIgnoreCase(currency)) {
                    throw new ChapaPaymentException("Idempotency key reused with a different currency");
                }
                return Reservation.duplicate(new ChapaInitializationResult(t.getTxRef(), t.getCheckoutUrl(),
                        String.valueOf(t.getSaleOrderId()), t.getStatus().name(),
                        t.getAmount().toPlainString(), t.getCurrency(), true));
            }
        }
        throw new ChapaPaymentException("Concurrent initialization conflict; retry", null);
    }

    private void assertSalePayable(SaleOrder sale) {
        if ("CANCELLED".equalsIgnoreCase(nz(sale.getStatus()))) {
            throw new ChapaPaymentException("Sale is cancelled; cannot take a Chapa payment");
        }
        if ("REFUNDED".equalsIgnoreCase(nz(sale.getPaymentStatus())) || "REFUNDED".equalsIgnoreCase(nz(sale.getStatus()))) {
            throw new ChapaPaymentException("Sale has been refunded; cannot take a Chapa payment");
        }
    }

    // ------------------------------------------------------------------
    // Phase 3: record outcome (short transaction)
    // ------------------------------------------------------------------

    private void recordInitializationSuccess(String txRef, String checkoutUrl, Reservation reservation) {
        chapaTransactionRepository.findByTxRefForUpdate(txRef).ifPresent(tx -> {
            tx.setCheckoutUrl(checkoutUrl);
            tx.setInitializedAt(LocalDateTime.now());
            tx.setInitializationAmbiguous(false);
            tx.setFailureReason(null);
            chapaTransactionRepository.save(tx);
            auditLogService.log(reservation.actor() == null ? null : reservation.actor().getId(),
                    reservation.actorName(),
                    "CHAPA_PAYMENT_INITIALIZED", "CHAPA_TRANSACTION", String.valueOf(tx.getId()),
                    "tx_ref=" + txRef + " sale=" + tx.getSaleOrderNumber()
                            + " amount=" + tx.getAmount().toPlainString() + " " + tx.getCurrency()
                            + " mode=" + properties.effectiveMode());
        });
        log.info("chapa.initialize persisted tx_ref={} sale={} status=PENDING", txRef, reservation.saleOrderNumber());
    }

    /** EXPLICIT provider rejection / failed init: release reservation; NOT left completed; NOT ambiguous. */
    private void recordInitializationRejected(String txRef, Reservation reservation, String reason) {
        chapaTransactionRepository.findByTxRefForUpdate(txRef).ifPresent(tx -> {
            if (tx.getStatus() == ChapaTransaction.Status.PENDING) {
                tx.setStatus(ChapaTransaction.Status.FAILED);   // terminal; reservation released; can retry NEW attempt
            }
            tx.setInitializationFailedAt(LocalDateTime.now());
            tx.setInitializationAmbiguous(false);
            tx.setFailureReason(sanitize(reason));
            tx.setReservationExpiresAt(LocalDateTime.now());
            chapaTransactionRepository.save(tx);
            auditLogService.log(reservation.actor() == null ? null : reservation.actor().getId(),
                    reservation.actorName(), "CHAPA_PAYMENT_INITIALIZATION_FAILED", "CHAPA_TRANSACTION",
                    String.valueOf(tx.getId()), "tx_ref=" + txRef + " reason=" + sanitize(reason));
        });
    }

    /**
     * AMBIGUOUS initialization (network timeout / unreadable response / provider
     * may have created the transaction): DO NOT mark FAILED, DO NOT release the
     * reservation, DO NOT auto-retry. Keep PENDING; reconcile via Chapa
     * verification ({@link #verifyAndSettleForSystem}) or admin recovery.
     */
    private void recordInitializationAmbiguous(String txRef, Reservation reservation, String reason) {
        chapaTransactionRepository.findByTxRefForUpdate(txRef).ifPresent(tx -> {
            tx.setInitializationAmbiguous(true);   // stays PENDING; reservation kept
            tx.setInitializationFailedAt(LocalDateTime.now());
            tx.setFailureReason(sanitize(reason));
            // reservation NOT released while provider outcome is ambiguous
            tx.setReservationExpiresAt(null);
            chapaTransactionRepository.save(tx);
            auditLogService.log(reservation.actor() == null ? null : reservation.actor().getId(),
                    reservation.actorName(), "CHAPA_PAYMENT_INITIALIZATION_AMBIGUOUS", "CHAPA_TRANSACTION",
                    String.valueOf(tx.getId()), "tx_ref=" + txRef + " reason=" + sanitize(reason));
        });
    }

    /** Pending reservation TTL (minutes); abandoned pending can be reclaimed. */
    public static final int RESERVATION_TTL_MINUTES = 30;

    /**
     * Reconciliation for an ambiguous initialization: ask Chapa's verification
     * API whether the provider created the transaction. Safe to call repeatedly;
     * never credits twice; clears the ambiguous flag. Not a retry of initialize.
     */
    public ChapaVerificationResult reconcileAmbiguousInitialization(String txRef, String tenantId) {
        // server-side re-verification does everything safely; nothing trusted
        return verifyAndSettleForSystem(txRef, "system-reconcile", "reconcile");
    }

    /** Reclaim abandoned pending reservations past expiry (not ambiguous, never initialized). */
    @Transactional
    public int reclaimExpiredReservations() {
        LocalDateTime now = LocalDateTime.now();
        int reclaimed = 0;
        for (ChapaTransaction tx : chapaTransactionRepository.findAll()) {
            if (tx.getStatus() == ChapaTransaction.Status.PENDING
                    && tx.getCheckoutUrl() == null
                    && !tx.isInitializationAmbiguous()       // not while provider outcome ambiguous
                    && tx.getReservationExpiresAt() != null
                    && tx.getReservationExpiresAt().isBefore(now)) {
                tx.setStatus(ChapaTransaction.Status.EXPIRED);
                tx.setFailureReason("Abandoned initialization reclaimed; reservation released");
                chapaTransactionRepository.save(tx);
                reclaimed++;
            }
        }
        return reclaimed;
    }

    // ------------------------------------------------------------------
    // small transaction helper (no locks held across external HTTP)
    // ------------------------------------------------------------------

    private <T> T inTx(java.util.function.Supplier<T> work) {
        if (transactionTemplate == null) return work.get();   // non-Spring unit test fallback
        T result = transactionTemplate.execute(status -> work.get());
        return result;
    }

    private void inTxVoid(Runnable work) {
        if (transactionTemplate == null) { work.run(); return; }
        transactionTemplate.executeWithoutResult(status -> work.run());
    }

    private record Reservation(String txRef, String saleOrderNumber, String saleOrderId,
                               String email, String firstName, String lastName, String phone,
                               Long chapaTransactionId, User actor, String actorName,
                               ChapaInitializationResult duplicateResult) {
        static Reservation duplicate(ChapaInitializationResult result) {
            return new Reservation(null, null, null, null, null, null, null, null, null, null, result);
        }
        Reservation(String txRef, String saleOrderNumber, String saleOrderId,
                    String email, String firstName, String lastName, String phone,
                    Long chapaTransactionId, User actor, String actorName) {
            this(txRef, saleOrderNumber, saleOrderId, email, firstName, lastName, phone,
                    chapaTransactionId, actor, actorName, null);
        }
    }
    // ------------------------------------------------------------------
    // Verification (server-side; never trust browser params or webhook fields)
    // ------------------------------------------------------------------

    /**
     * Server-side verification in three short transactions. No database lock is
     * held while Chapa is called, but settlement (chapa status + payment + sale)
     * is atomic in one transaction.
     */
    public ChapaVerificationResult verifyAndSettle(String txRef, User actor, String actorName, String tenantId, String source) {
        requireEnabled();
        if (txRef == null || txRef.isBlank()) {
            throw new ChapaTransactionNotFoundException("A transaction reference is required");
        }
        String tenant = tenantId == null || tenantId.isBlank() ? "default" : tenantId;
        return TenantContext.callAs(tenant,
                () -> verifyAndSettleInTenant(txRef, actor, actorName, tenant, source));
    }

    private ChapaVerificationResult verifyAndSettleInTenant(String txRef, User actor, String actorName,
                                                             String tenant, String source) {
        String settledBy = actorName == null || actorName.isBlank() ? "system" : actorName;

        // ===== PHASE A (short DB tx): authorize + snapshot + attempt bookkeeping =====
        VerifySnapshot snapshot = inTx(() -> prepareVerification(txRef, actor, tenant, source));
        if (snapshot.result() != null) {
            return snapshot.result(); // already processed / terminal: no Chapa call, no credit
        }

        // ===== PHASE B (NO DB tx, NO locks): official Chapa verification =====
        ChapaVerifyResponse verification;
        try {
            verification = chapaClient.verifyTransaction(txRef);
        } catch (ChapaVerificationUnavailableException e) {
            inTxVoid(() -> recordVerificationUnavailable(txRef, e.getMessage()));
            log.warn("chapa.verify unavailable tx_ref={} source={}", txRef, source);
            throw e;
        }

        // ===== PHASE C (short DB tx): re-lock, re-check, validate, settle atomically =====
        return inTx(() -> applyVerification(txRef, snapshot, verification, actor, tenant, settledBy, source));
    }

    /** Immutable authorization snapshot carried between verification phases. */
    private record VerifySnapshot(Long saleOrderId, BigDecimal amount, String currency,
                                  String tenantId, ChapaVerificationResult result) {
    }

    private VerifySnapshot prepareVerification(String txRef, User actor, String tenant, String source) {
        // find by LOCAL server-generated reference only
        ChapaTransaction tx = chapaTransactionRepository.findByTxRef(txRef)
                .orElseThrow(() -> new ChapaTransactionNotFoundException("Unknown transaction reference"));
        if (!tenant.equals(tx.getTenantId())) {
            throw new ChapaAccessDeniedException("Transaction does not belong to this tenant");
        }
        // brief row lock: check already-processed / terminal under lock
        ChapaTransaction locked = chapaTransactionRepository.findByTxRefForUpdate(txRef)
                .orElseThrow(() -> new ChapaTransactionNotFoundException("Unknown transaction reference"));
        if (locked.getStatus() == ChapaTransaction.Status.COMPLETED) {
            BigDecimal paid = nz(paymentRepository.sumCompletedForSale(locked.getSaleOrderId()));
            BigDecimal total = saleTotal(locked.getSaleOrderId());
            return new VerifySnapshot(null, null, null, null,
                    ChapaVerificationResult.of(locked, true, true,
                            "Transaction already verified; not credited again",
                            paid, total.subtract(paid), salePaymentStatus(locked.getSaleOrderId())));
        }
        if (locked.getStatus() == ChapaTransaction.Status.FAILED
                || locked.getStatus() == ChapaTransaction.Status.CANCELLED
                || locked.getStatus() == ChapaTransaction.Status.EXPIRED) {
            BigDecimal paid = nz(paymentRepository.sumCompletedForSale(locked.getSaleOrderId()));
            BigDecimal total = saleTotal(locked.getSaleOrderId());
            return new VerifySnapshot(null, null, null, null,
                    ChapaVerificationResult.of(locked, false, true,
                            "Transaction is " + locked.getStatus() + "; no payment recorded",
                            paid, total.subtract(paid), salePaymentStatus(locked.getSaleOrderId())));
        }
        SaleOrder sale = saleOrderRepository.findByIdForUpdate(locked.getSaleOrderId()).orElse(null);
        if (sale == null) {
            throw new ChapaTransactionNotFoundException("Sale not found for transaction");
        }
        if (actor != null) {
            requireSaleAccessible(actor, sale, tenant);
        }
        locked.setVerificationAttempts(locked.getVerificationAttempts() + 1);
        locked.setLastVerificationAttemptAt(LocalDateTime.now());
        chapaTransactionRepository.save(locked);
        return new VerifySnapshot(locked.getSaleOrderId(), locked.getAmount(), locked.getCurrency(),
                locked.getTenantId(), null);
    }

    private void recordVerificationUnavailable(String txRef, String reason) {
        chapaTransactionRepository.findByTxRef(txRef).ifPresent(tx -> {
            tx.setFailureReason(sanitize(reason)); // status stays PENDING; safe retry
            chapaTransactionRepository.save(tx);
        });
    }

    private ChapaVerificationResult applyVerification(String txRef, VerifySnapshot snapshot,
                                                       ChapaVerifyResponse verification, User actor,
                                                       String tenant, String settledBy, String source) {
        ChapaTransaction tx = chapaTransactionRepository.findByTxRefForUpdate(txRef)
                .orElseThrow(() -> new ChapaTransactionNotFoundException("Unknown transaction reference"));
        // another worker may have settled while we were calling Chapa
        if (tx.getStatus() == ChapaTransaction.Status.COMPLETED) {
            BigDecimal paid = nz(paymentRepository.sumCompletedForSale(tx.getSaleOrderId()));
            BigDecimal total = saleTotal(tx.getSaleOrderId());
            return ChapaVerificationResult.of(tx, true, true, "Transaction already verified; not credited again",
                    paid, total.subtract(paid), salePaymentStatus(tx.getSaleOrderId()));
        }
        if (tx.getStatus() == ChapaTransaction.Status.FAILED
                || tx.getStatus() == ChapaTransaction.Status.CANCELLED
                || tx.getStatus() == ChapaTransaction.Status.EXPIRED) {
            BigDecimal paid = nz(paymentRepository.sumCompletedForSale(tx.getSaleOrderId()));
            BigDecimal total = saleTotal(tx.getSaleOrderId());
            return ChapaVerificationResult.of(tx, false, true,
                    "Transaction is " + tx.getStatus() + "; no payment recorded",
                    paid, total.subtract(paid), salePaymentStatus(tx.getSaleOrderId()));
        }
        if (!tenant.equals(tx.getTenantId())) {
            throw new ChapaAccessDeniedException("Transaction does not belong to this tenant");
        }
        SaleOrder sale = saleOrderRepository.findByIdForUpdate(snapshot.saleOrderId()).orElse(null);
        if (sale == null) {
            throw new ChapaTransactionNotFoundException("Sale not found for transaction");
        }
        if (actor != null) {
            requireSaleAccessible(actor, sale, tenant);
        }

        ChapaVerifyResponse.Data data = verification == null ? null : verification.data();
        ChapaTransaction.Status external = ChapaStatusMapper.toInternal(
                verification != null && verification.apiSucceeded() && data != null ? data.status() : null);

        String providerMessage = verification == null ? null : verification.message();
        String mismatch = null;
        if (data == null || !verification.apiSucceeded()) {
            mismatch = "Chapa verification did not return a successful response";
        } else if (data.txRef() == null || !txRef.equals(data.txRef())) {
            mismatch = "Transaction reference mismatch";
        } else if (data.amount() == null || !amountMatches(data.amount(), snapshot.amount())) {
            mismatch = "Amount mismatch";
        } else if (data.currency() == null || !snapshot.currency().equalsIgnoreCase(data.currency().trim())) {
            mismatch = "Currency mismatch";
        } else if (properties.isSandbox()
                && data.mode() != null
                && !"test".equalsIgnoreCase(data.mode().trim())) {
            mismatch = "Chapa mode mismatch (sandbox requires test mode)";
        } else if (properties.isLive()
                && data.mode() != null
                && !"live".equalsIgnoreCase(data.mode().trim())) {
            mismatch = "Chapa mode mismatch (live requires live mode)";
        }

        if (data != null) {
            if (data.reference() != null && !data.reference().isBlank()) {
                tx.setChapaReference(data.reference());
            }
            if (data.mode() != null) {
                tx.setChapaMode(data.mode());
            }
        }

        if (mismatch != null) {
            tx.setFailureReason(sanitize(mismatch + (providerMessage == null ? "" : " (" + providerMessage + ")")));
            chapaTransactionRepository.save(tx);
            log.warn("chapa.verify mismatch tx_ref={} reason={}", txRef, mismatch);
            return ChapaVerificationResult.of(tx, false, false, mismatch,
                    nz(paymentRepository.sumCompletedForSale(tx.getSaleOrderId())),
                    saleTotal(sale).subtract(nz(paymentRepository.sumCompletedForSale(tx.getSaleOrderId()))),
                    sale.getPaymentStatus());
        }

        if (!ChapaStatusMapper.isLegalTransition(tx.getStatus(), external)) {
            tx.setFailureReason("Illegal state transition " + tx.getStatus() + "->" + external);
            chapaTransactionRepository.save(tx);
            return ChapaVerificationResult.of(tx, false, false, tx.getFailureReason(),
                    nz(paymentRepository.sumCompletedForSale(tx.getSaleOrderId())),
                    saleTotal(sale).subtract(nz(paymentRepository.sumCompletedForSale(tx.getSaleOrderId()))),
                    sale.getPaymentStatus());
        }

        tx.setVerifiedAt(LocalDateTime.now());
        tx.setFailureReason(null);

        if (external != ChapaTransaction.Status.COMPLETED) {
            tx.setStatus(external);
            chapaTransactionRepository.save(tx);
            String msg = switch (external) {
                case FAILED -> "Payment failed at Chapa; no payment recorded";
                case CANCELLED -> "Payment cancelled; no payment recorded";
                case EXPIRED -> "Payment expired; no payment recorded";
                case UNKNOWN -> "Unknown transaction status; no payment recorded; safe retry";
                case PENDING -> "Payment still pending at Chapa; no payment recorded; safe retry";
                case COMPLETED -> "Payment completed"; // unreachable
            };
            BigDecimal paid = nz(paymentRepository.sumCompletedForSale(tx.getSaleOrderId()));
            return ChapaVerificationResult.of(tx, false, false, msg, paid,
                    saleTotal(sale).subtract(paid), sale.getPaymentStatus());
        }

        // SUCCESS: payment + sale + chapa status are written in ONE transaction
        return settleCompleted(tx, sale, settledBy, actor, source);
    }

    private ChapaVerificationResult settleCompleted(ChapaTransaction tx, SaleOrder sale,
                                                    String settledBy, User actor, String source) {
        // Defensive re-check under the sale lock: never credit beyond outstanding.
        BigDecimal completed = nz(paymentRepository.sumCompletedForSale(sale.getId()));
        BigDecimal outstanding = nz(sale.getFinalAmount()).subtract(completed);
        if (tx.getAmount().compareTo(outstanding) > 0) {
            // Chapa says success, but concurrent activity changed the balance.
            // Never credit more than outstanding; keep pending for manual review.
            tx.setFailureReason(sanitize("Insufficient outstanding at settlement; manual review required"));
            chapaTransactionRepository.save(tx);
            log.error("chapa.settle blocked tx_ref={} amount={} outstanding={}",
                    tx.getTxRef(), tx.getAmount(), outstanding);
            return ChapaVerificationResult.of(tx, false, false, tx.getFailureReason(),
                    completed, outstanding, sale.getPaymentStatus());
        }

        com.inventory.backend.model.Payment payment;
        try {
            payment = financeService.recordSalePayment(
                    sale.getId(),
                    tx.getAmount(),
                    FinanceService.PAYMENT_METHOD_CHAPA,
                    tx.getTxRef(),                       // Chapa transaction reference -> externalReference
                    "Chapa sandbox payment tx_ref=" + tx.getTxRef()
                            + (tx.getChapaReference() == null ? "" : " chapa_ref=" + tx.getChapaReference()));
        } catch (IllegalArgumentException e) {
            // e.g. outstanding changed concurrently; never credit; keep pending.
            // Database failures are NOT swallowed: they propagate so the whole
            // transaction rolls back, keeping chapa + payment + sale consistent.
            tx.setFailureReason(sanitize(e.getMessage()));
            chapaTransactionRepository.save(tx);
            log.error("chapa.settle rejected tx_ref={} reason={}", tx.getTxRef(), e.getMessage());
            BigDecimal paid = nz(paymentRepository.sumCompletedForSale(sale.getId()));
            return ChapaVerificationResult.of(tx, false, false, tx.getFailureReason(),
                    paid, saleTotal(sale).subtract(paid), sale.getPaymentStatus());
        }

        // Atomic exactly-once transition PENDING/UNKNOWN -> COMPLETED.
        tx.setStatus(ChapaTransaction.Status.COMPLETED);
        tx.setPaymentId(payment.getId());
        tx.setSettledBy(settledBy);
        tx.setSettledAt(LocalDateTime.now());
        chapaTransactionRepository.save(tx);

        auditLogService.log(actor == null ? null : actor.getId(), settledBy,
                "CHAPA_PAYMENT_COMPLETED", "CHAPA_TRANSACTION", String.valueOf(tx.getId()),
                "tx_ref=" + tx.getTxRef() + " payment=" + payment.getId()
                        + " sale=" + sale.getOrderNumber() + " amount=" + tx.getAmount().toPlainString()
                        + " " + tx.getCurrency() + " source=" + source);

        BigDecimal paid = nz(paymentRepository.sumCompletedForSale(sale.getId()));
        BigDecimal total = saleTotal(sale);
        log.info("chapa.settle completed tx_ref={} payment={} sale={}", tx.getTxRef(), payment.getId(), sale.getOrderNumber());
        return ChapaVerificationResult.of(tx, true, false, "Payment verified and recorded",
                paid, total.subtract(paid), salePaymentStatus(sale));
    }

    // ------------------------------------------------------------------
    // Webhook (public endpoint; authenticity via signature + server re-verification)
    // ------------------------------------------------------------------

    /**
     * System-triggered verification (callback / webhook): no authenticated
     * tenant; the transaction's own tenant is used, actor is system. Nothing
     * is trusted from the caller beyond the transaction reference.
     *
     * <p>No outer transaction is used: {@code verifyAndSettle} manages its own
     * short transactions so no row lock is held across the Chapa HTTP call.
     */
    public ChapaVerificationResult verifyAndSettleForSystem(String txRef, String actorName, String source) {
        ChapaTransaction peek = chapaTransactionRepository.findByTxRef(txRef)
                .orElseThrow(() -> new ChapaTransactionNotFoundException("Unknown transaction reference"));
        return verifyAndSettle(txRef, null, actorName, peek.getTenantId(), source);
    }

    /**
     * Processes a signature-verified Chapa webhook. NOT transactional here:
     * the event row and the settlement are separate transactions so a
     * duplicate can be acknowledged even when reprocessing fails.
     *
     * <p>Nothing in the payload is trusted: only {@code tx_ref} is used to
     * find the local transaction; settlement re-verifies reference, amount,
     * currency and status against Chapa's verification API. Payout webhooks
     * are ignored. Duplicate events are acknowledged without reprocessing.
     */
    public ChapaWebhookResult processWebhook(ChapaWebhookPayload payload, String eventKey) {
        // Payout/transfer events are NOT incoming customer payments.
        if (payload == null) {
            return ChapaWebhookResult.ignored("empty payload");
        }
        if (payload.isPayout()) {
            recordWebhookEvent(eventKey, payload, ChapaWebhookEvent.ProcessingStatus.PROCESSED, null);
            return ChapaWebhookResult.ignored("payout events are not customer payments");
        }

        // ---- duplicate event detection (database-backed, unique event key) ----
        if (chapaWebhookEventRepository.existsByEventKey(eventKey)) {
            markWebhookOnTransaction(payload.txRef(), eventKey,
                    ChapaTransactionStatus.DUPLICATE_WEBHOOK, null);
            return ChapaWebhookResult.duplicateEvent();
        }

        // claim the event key first (unique constraint backstops concurrent redelivery)
        ChapaWebhookEvent event = new ChapaWebhookEvent();
        event.setEventKey(eventKey);
        event.setEventType(payload.event());
        event.setTxRef(payload.txRef());
        event.setProcessingStatus(ChapaWebhookEvent.ProcessingStatus.RECEIVED);
        event.setPayloadSummary(sanitizedSummary(payload));
        try {
            event = chapaWebhookEventRepository.saveAndFlush(event);
        } catch (DataIntegrityViolationException e) {
            return ChapaWebhookResult.duplicateEvent();
        }

        String txRef = payload.txRef();
        if (txRef == null || txRef.isBlank()) {
            event.setProcessingStatus(ChapaWebhookEvent.ProcessingStatus.PROCESSED);
            event.setProcessedAt(LocalDateTime.now());
            chapaWebhookEventRepository.save(event);
            return ChapaWebhookResult.ignored("no tx_ref");
        }

        // locate local transaction; unknown references are acknowledged, not leaked
        var existing = chapaTransactionRepository.findByTxRef(txRef);
        if (existing.isEmpty()) {
            event.setProcessingStatus(ChapaWebhookEvent.ProcessingStatus.PROCESSED);
            event.setProcessedAt(LocalDateTime.now());
            chapaWebhookEventRepository.save(event);
            return ChapaWebhookResult.ignored("unknown tx_ref");
        }

        ChapaTransaction tx = existing.get();
        markWebhookOnTransaction(txRef, eventKey, ChapaTransactionStatus.RECEIVED_WEBHOOK, null);

        try {
            // tenant taken from OUR record, never from the payload; nothing trusted
            ChapaVerificationResult result = verifyAndSettle(
                    txRef, null, "system-webhook", tx.getTenantId(), "webhook");
                event.setProcessingStatus(ChapaWebhookEvent.ProcessingStatus.PROCESSED);
            event.setProcessedAt(LocalDateTime.now());
            chapaWebhookEventRepository.save(event);
            markWebhookOnTransaction(txRef, eventKey, ChapaTransactionStatus.PROCESSED_WEBHOOK, null);
            log.info("chapa.webhook processed tx_ref={} status={} verified={}",
                    txRef, result.status(), result.verified());
            return ChapaWebhookResult.processed();
        } catch (ChapaVerificationUnavailableException e) {
            // Chapa verification temporarily down: do NOT acknowledge as done;
            // leave pending; safe retry by Chapa (200 would stop retries).
            event.setProcessingStatus(ChapaWebhookEvent.ProcessingStatus.ERROR);
            event.setError(sanitize(e.getMessage()));
            event.setProcessedAt(LocalDateTime.now());
            chapaWebhookEventRepository.save(event);
            markWebhookOnTransaction(txRef, eventKey, ChapaTransactionStatus.WEBHOOK_ERROR, sanitize(e.getMessage()));
            // event key retained so Chapa's retry is recognized... release it for retry:
            chapaWebhookEventRepository.delete(event);
            chapaWebhookEventRepository.flush();
            throw e;
        } catch (ChapaException e) {
            event.setProcessingStatus(ChapaWebhookEvent.ProcessingStatus.ERROR);
            event.setError(sanitize(e.getMessage()));
            event.setProcessedAt(LocalDateTime.now());
            chapaWebhookEventRepository.save(event);
            markWebhookOnTransaction(txRef, eventKey, ChapaTransactionStatus.WEBHOOK_ERROR, sanitize(e.getMessage()));
            // Acknowledge receipt to stop infinite retries, but never report the
            // event as successfully processed when it was not safely handled.
            return ChapaWebhookResult.failed(sanitize(e.getMessage()));
        }
    }

    /** Webhook status constants for chapa_transactions.webhook_status. */
    public static final class ChapaTransactionStatus {
        public static final String NOT_RECEIVED = "NOT_RECEIVED";
        public static final String RECEIVED_WEBHOOK = "RECEIVED";
        public static final String PROCESSED_WEBHOOK = "PROCESSED";
        public static final String DUPLICATE_WEBHOOK = "DUPLICATE";
        public static final String WEBHOOK_ERROR = "ERROR";

        private ChapaTransactionStatus() {
        }
    }

    private void recordWebhookEvent(String eventKey, ChapaWebhookPayload payload,
                                    ChapaWebhookEvent.ProcessingStatus status, String error) {
        try {
            ChapaWebhookEvent event = new ChapaWebhookEvent();
            event.setEventKey(eventKey);
            event.setEventType(payload == null ? null : payload.event());
            event.setTxRef(payload == null ? null : payload.txRef());
            event.setProcessingStatus(status);
            event.setError(error);
            event.setPayloadSummary(sanitizedSummary(payload));
            event.setProcessedAt(LocalDateTime.now());
            chapaWebhookEventRepository.save(event);
        } catch (DataIntegrityViolationException ignored) {
            // already recorded; nothing sensitive is leaked
        }
    }

    private void markWebhookOnTransaction(String txRef, String eventKey, String status, String error) {
        if (txRef == null || txRef.isBlank()) return;
        chapaTransactionRepository.findByTxRef(txRef).ifPresent(tx -> {
            tx.setWebhookEventId(eventKey);
            tx.setWebhookStatus(status);
            tx.setWebhookReceivedAt(LocalDateTime.now());
            if (ChapaTransactionStatus.PROCESSED_WEBHOOK.equals(status)) {
                tx.setWebhookProcessedAt(LocalDateTime.now());
            }
            if (error != null) {
                tx.setFailureReason(sanitize(error));
            }
            chapaTransactionRepository.save(tx);
        });
    }

    /**
     * Deterministic event key. Chapa's standard transaction webhook carries no
     * explicit event id, so we derive one from the event's stable fields; a
     * redelivery of the same event yields the same key (unique in the DB).
     */
    public static String webhookEventKey(ChapaWebhookPayload p) {
        if (p == null) return sha256Hex("empty");
        String canonical = String.join("|",
                nz(p.event()), nz(p.type()), nz(p.txRef()), nz(p.reference()),
                nz(p.status()), nz(p.updatedAt()), nz(p.amount()), nz(p.currency()), nz(p.mode()));
        return sha256Hex(canonical);
    }

    public static String sha256Hex(String value) {
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    /** Sanitized summary; no secrets, card data, or full customer PII. */
    private static String sanitizedSummary(ChapaWebhookPayload p) {
        if (p == null) return null;
        String summary = "event=" + nz(p.event()) + " type=" + nz(p.type())
                + " tx_ref=" + nz(p.txRef()) + " reference=" + nz(p.reference())
                + " status=" + nz(p.status()) + " amount=" + nz(p.amount())
                + " currency=" + nz(p.currency()) + " mode=" + nz(p.mode());
        return summary.length() > 1900 ? summary.substring(0, 1900) : summary;
    }

    // ------------------------------------------------------------------
    // Read API
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public ChapaTransaction getTransaction(String txRef, String tenantId) {
        ChapaTransaction tx = chapaTransactionRepository.findByTxRef(txRef)
                .orElseThrow(() -> new ChapaTransactionNotFoundException("Unknown transaction reference"));
        String tenant = tenantId == null || tenantId.isBlank() ? "default" : tenantId;
        if (!tenant.equals(tx.getTenantId())) {
            throw new ChapaAccessDeniedException("Transaction does not belong to this tenant");
        }
        return tx;
    }

    @Transactional(readOnly = true)
    public List<ChapaTransaction> listForSale(Long saleOrderId, String tenantId) {
        String tenant = tenantId == null || tenantId.isBlank() ? "default" : tenantId;
        return chapaTransactionRepository.findBySaleOrderIdAndStatus(saleOrderId, ChapaTransaction.Status.PENDING)
                .stream().filter(t -> tenant.equals(t.getTenantId())).toList();
    }

    /** Completed Chapa transactions for a sale (used to select a refundable payment). */
    @Transactional(readOnly = true)
    public List<ChapaTransaction> listCompletedForSale(Long saleOrderId, String tenantId) {
        String tenant = tenantId == null || tenantId.isBlank() ? "default" : tenantId;
        return chapaTransactionRepository.findBySaleOrderIdAndStatus(saleOrderId, ChapaTransaction.Status.COMPLETED)
                .stream().filter(t -> tenant.equals(t.getTenantId())).toList();
    }

    public boolean isEnabled() {
        return properties.isEnabled();
    }

    public String mode() {
        return properties.effectiveMode();
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private void requireEnabled() {
        if (!properties.isEnabled()) {
            throw new ChapaConfigurationException("Chapa is disabled (CHAPA_ENABLED=false); use manual payment methods");
        }
        if (!properties.hasSecretKey()) {
            throw new ChapaConfigurationException("CHAPA_SECRET_KEY is not configured");
        }
    }

    private void validateCommand(ChapaInitializeCommand command) {
        if (command == null || command.saleOrderId() == null) {
            throw new ChapaPaymentException("saleOrderId is required");
        }
        // amount normalized + validated here; outstanding checked under lock
        normalizedAmount(command.amount());
    }

    /** Positive, at most 2 decimal places, bounded. */
    public static BigDecimal normalizedAmount(BigDecimal amount) {
        if (amount == null) {
            throw new ChapaPaymentException("A positive amount is required");
        }
        if (amount.stripTrailingZeros().scale() > 2) {
            throw new ChapaPaymentException("Amount must have at most 2 decimal places");
        }
        BigDecimal normalized = amount.setScale(2, RoundingMode.HALF_UP);
        if (normalized.signum() <= 0) {
            throw new ChapaPaymentException("Amount must be positive");
        }
        if (normalized.compareTo(MAX_AMOUNT) > 0) {
            throw new ChapaPaymentException("Amount exceeds maximum");
        }
        return normalized;
    }

    private static boolean amountMatches(String chapaAmount, BigDecimal expected) {
        try {
            return new BigDecimal(chapaAmount.trim()).setScale(2, RoundingMode.HALF_UP)
                    .compareTo(expected.setScale(2, RoundingMode.HALF_UP)) == 0;
        } catch (NumberFormatException | ArithmeticException e) {
            return false;
        }
    }

    /** Tenant + permitted-branch check; throws on violation. */
    public void requireSaleAccessible(User actor, SaleOrder sale, String tenant) {
        // tenant/organization ownership
        String saleTenant = sale.getCreatedBy() == null
                || sale.getCreatedBy().getTenantId() == null
                || sale.getCreatedBy().getTenantId().isBlank()
                ? "default" : sale.getCreatedBy().getTenantId();
        String currentTenant = tenant == null || tenant.isBlank() ? "default" : tenant;
        if (!saleTenant.equals(currentTenant)) {
            throw new ChapaAccessDeniedException("Sale does not belong to this tenant");
        }
        if (actor == null) {
            throw new ChapaAccessDeniedException("Authentication required");
        }
        if (!isBranchPermitted(actor, sale)) {
            throw new ChapaAccessDeniedException("Sale is outside your permitted branch/warehouse");
        }
    }

    /** Permitted branch: unassigned staff or matching warehouse/branch, or wide readers. */
    public boolean isBranchPermitted(User actor, SaleOrder sale) {
        String selectedBranchId = com.inventory.backend.tenant.BranchContext.getCurrentBranchId();
        if (selectedBranchId != null && sale.getBranch() != null
                && !selectedBranchId.equals(sale.getBranch().getId())) {
            return false;
        }
        Warehouse warehouse = sale.getWarehouse();
        if (warehouse == null) {
            return true;
        }
        if (hasAuthority(actor, "SALES_REPORT_VIEW") || hasAuthority(actor, "REPORT_VIEW")
                || hasAuthority(actor, "ROLE_SUPER_ADMIN")) {
            return true;
        }
        String assignedWarehouse = firstNonBlank(actor.getWarehouse(), null);
        String assignedBranch = firstNonBlank(actor.getBranch(), null);
        if (assignedWarehouse == null && assignedBranch == null) {
            return true; // staff not restricted to a specific branch
        }
        String warehouseName = warehouse.getName();
        String warehouseId = String.valueOf(warehouse.getId());
        return eq(assignedWarehouse, warehouseName) || eq(assignedBranch, warehouseName)
                || eq(assignedWarehouse, warehouseId) || eq(assignedBranch, warehouseId);
    }

    public boolean hasAuthority(User actor, String authority) {
        // User-level check via effective permissions + role
        if (actor.getRole() != null && ("SUPER_ADMIN".equalsIgnoreCase(actor.getRole().getName())
                || authority.equalsIgnoreCase(actor.getRole().getName()))) {
            return true;
        }
        return actor.getEffectivePermissions().stream()
                .anyMatch(p -> authority.equalsIgnoreCase(p.getName()));
    }

    private static boolean eq(String a, String b) {
        return a != null && b != null && a.trim().equalsIgnoreCase(b.trim());
    }

    /** Server-generated, unpredictable, unique-per-database transaction reference. */
    public String generateTxRef() {
        byte[] random = new byte[16];
        String txRef;
        do {
            SECURE_RANDOM.nextBytes(random);
            txRef = "SF-" + HexFormat.of().formatHex(random);
        } while (chapaTransactionRepository.existsByTxRef(txRef));
        return txRef;
    }

    private String callbackUrlFor(String txRef) {
        return properties.getCallbackUrl();
    }

    /** Append our tx_ref to the return URL; never an open redirect. */
    private String returnUrlFor(String txRef) {
        String base = properties.getReturnUrl();
        if (base == null || base.isBlank()) {
            return base;
        }
        String separator = base.contains("?") ? "&" : "?";
        return base + separator + "tx_ref=" + txRef;
    }

    private static String[] splitName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return new String[]{null, null};
        }
        String trimmed = fullName.trim().replaceAll("\\s+", " ");
        int idx = trimmed.indexOf(' ');
        if (idx < 0) {
            return new String[]{trimmed, trimmed}; // single name; satisfy Chapa's two required fields
        }
        return new String[]{trimmed.substring(0, idx), trimmed.substring(idx + 1)};
    }

    private static String normalizePhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return null; // optional per Chapa
        }
        return phone.trim();
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) return a.trim();
        if (b != null && !b.isBlank()) return b.trim();
        return null;
    }

    private static String nz(String v) {
        return v == null ? "" : v;
    }

    private static BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private BigDecimal saleTotal(Long saleOrderId) {
        return saleOrderRepository.findById(saleOrderId).map(this::saleTotal).orElse(BigDecimal.ZERO);
    }

    private BigDecimal saleTotal(SaleOrder sale) {
        return nz(sale.getFinalAmount());
    }

    private String salePaymentStatus(Long saleOrderId) {
        return saleOrderRepository.findById(saleOrderId).map(SaleOrder::getPaymentStatus).orElse(null);
    }

    private String salePaymentStatus(SaleOrder sale) {
        return sale.getPaymentStatus();
    }

    private String actorName(User actor) {
        return actor == null ? "system" : actor.getUsername();
    }

    /** Strip anything that could leak secrets; bound length. */
    public static String sanitize(String message) {
        if (message == null) return null;
        String cleaned = message
                .replaceAll("(?i)CHASECK[_A-Za-z0-9-]*", "[REDACTED]")
                .replaceAll("(?i)Bearer\\s+\\S+", "Bearer [REDACTED]")
                .replaceAll("(?i)(secret|key|token)\\s*[:=]\\s*\\S+", "$1=[REDACTED]");
        return cleaned.length() > 480 ? cleaned.substring(0, 480) : cleaned;
    }

    /** Actor name from security context (for webhook/system callers use "system"). */
    public static String currentActorName() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getName() == null || "anonymousUser".equals(auth.getName())) {
            return "system";
        }
        return auth.getName();
    }

    /** Tenant from StockFlow's TenantContext. */
    public static String currentTenant() {
        return TenantContext.getCurrentTenantId();
    }

    // ------------------------------------------------------------------
    // Command
    // ------------------------------------------------------------------

    public record ChapaInitializeCommand(
            Long saleOrderId,
            BigDecimal amount,
            String currency,
            String customerEmail,
            String firstName,
            String lastName,
            String phoneNumber,
            String idempotencyKey
    ) {
    }
}



