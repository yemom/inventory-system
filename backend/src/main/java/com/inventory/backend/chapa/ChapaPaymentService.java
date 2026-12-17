package com.inventory.backend.chapa;

import com.inventory.backend.model.Customer;
import com.inventory.backend.model.Organization;
import com.inventory.backend.model.Payment;
import com.inventory.backend.model.SaleOrder;
import com.inventory.backend.model.StockReservation;
import com.inventory.backend.model.User;
import com.inventory.backend.model.Warehouse;
import com.inventory.backend.repository.OrganizationRepository;
import com.inventory.backend.repository.PaymentRepository;
import com.inventory.backend.repository.SaleOrderRepository;
import com.inventory.backend.repository.StockReservationRepository;
import com.inventory.backend.service.AuditLogService;
import com.inventory.backend.service.FinanceService;
import com.inventory.backend.service.StockReservationService;
import com.inventory.backend.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Orchestrates the Chapa payment lifecycle on top of StockFlow's payment ledger
 * and temporary stock reservation service.
 *
 * <p>Locking order across all transactions:
 * {@code SaleOrder -> ChapaTransaction -> StockReservation -> Product -> WarehouseStock}.
 * No database transaction or lock is ever held during outbound Chapa HTTP calls.
 */
@Service
public class ChapaPaymentService {

    private static final Logger log = LoggerFactory.getLogger(ChapaPaymentService.class);

    public static final String CURRENCY_ETB = ChapaProperties.CURRENCY_ETB;
    public static final BigDecimal MAX_AMOUNT = new BigDecimal("9999999999999.99");

    /** Fallback constant only; authoritative duration comes from {@link ChapaProperties#getStockReservationMinutes()}. */
    public static final int RESERVATION_TTL_MINUTES = 15;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final ChapaProperties properties;
    private final ChapaClient chapaClient;
    private final ChapaTransactionRepository chapaTransactionRepository;
    private final ChapaWebhookEventRepository chapaWebhookEventRepository;
    private final SaleOrderRepository saleOrderRepository;
    private final PaymentRepository paymentRepository;
    private final FinanceService financeService;
    private final AuditLogService auditLogService;
    private final StockReservationService stockReservationService;
    private final StockReservationRepository stockReservationRepository;
    private final OrganizationRepository organizationRepository;
    private final TransactionTemplate transactionTemplate;
    private final TransactionTemplate requiresNewTemplate;

    /** Compatibility constructor for unit tests without reservation/org beans. */
    public ChapaPaymentService(ChapaProperties properties,
                               ChapaClient chapaClient,
                               ChapaTransactionRepository chapaTransactionRepository,
                               ChapaWebhookEventRepository chapaWebhookEventRepository,
                               SaleOrderRepository saleOrderRepository,
                               PaymentRepository paymentRepository,
                               FinanceService financeService,
                               AuditLogService auditLogService,
                               PlatformTransactionManager transactionManager) {
        this(properties, chapaClient, chapaTransactionRepository, chapaWebhookEventRepository,
                saleOrderRepository, paymentRepository, financeService, auditLogService,
                transactionManager, null, null, null);
    }

    @Autowired
    public ChapaPaymentService(ChapaProperties properties,
                               ChapaClient chapaClient,
                               ChapaTransactionRepository chapaTransactionRepository,
                               ChapaWebhookEventRepository chapaWebhookEventRepository,
                               SaleOrderRepository saleOrderRepository,
                               PaymentRepository paymentRepository,
                               FinanceService financeService,
                               AuditLogService auditLogService,
                               PlatformTransactionManager transactionManager,
                               StockReservationService stockReservationService,
                               StockReservationRepository stockReservationRepository,
                               OrganizationRepository organizationRepository) {
        this.transactionTemplate = transactionManager == null
                ? null : new TransactionTemplate(transactionManager);
        if (transactionManager == null) {
            this.requiresNewTemplate = null;
        } else {
            this.requiresNewTemplate = new TransactionTemplate(transactionManager);
            this.requiresNewTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        }
        this.properties = properties;
        this.chapaClient = chapaClient;
        this.chapaTransactionRepository = chapaTransactionRepository;
        this.chapaWebhookEventRepository = chapaWebhookEventRepository;
        this.saleOrderRepository = saleOrderRepository;
        this.paymentRepository = paymentRepository;
        this.financeService = financeService;
        this.auditLogService = auditLogService;
        this.stockReservationService = stockReservationService;
        this.stockReservationRepository = stockReservationRepository;
        this.organizationRepository = organizationRepository;
    }

    public int reservationTtlMinutes() {
        return Math.max(1, properties.getStockReservationMinutes());
    }

    // ------------------------------------------------------------------
    // Initialization
    // ------------------------------------------------------------------

    public ChapaInitializationResult initialize(ChapaInitializeCommand command, User actor, String tenantId) {
        requireEnabled();
        validateCommand(command);

        String tenant = tenantId == null || tenantId.isBlank() ? "default" : tenantId;
        return TenantContext.callAs(tenant, () -> initializeInTenant(command, actor, tenant));
    }

    private ChapaInitializationResult initializeInTenant(ChapaInitializeCommand command, User actor, String tenant) {
        long startedAt = System.nanoTime();
        BigDecimal amount = normalizedAmount(command.amount());
        String currency = command.currency() == null || command.currency().isBlank()
                ? CURRENCY_ETB : command.currency().trim().toUpperCase();
        if (!CURRENCY_ETB.equals(currency)) {
            throw new ChapaPaymentException("Only ETB is supported for Chapa in this flow (got " + currency + ")");
        }
        String key = command.idempotencyKey() == null || command.idempotencyKey().isBlank()
                ? null : command.idempotencyKey().trim();

        // ============ PHASE 1: short DB tx, no external HTTP ============
        // A concurrent request with the same idempotency key may be between
        // reserving its PENDING row and persisting the provider checkout URL.
        // That is not an ambiguous provider outcome: wait outside the lock
        // (holding it would block the winner's own phase 3) and retry.
        Reservation reservation = reserveSlotWithRetry(command, actor, tenant, amount, currency, key);
        if (reservation.duplicateResult() != null) {
            return reservation.duplicateResult();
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
            if (!ChapaCheckoutUrlValidator.isSafeCheckoutUrl(
                    checkoutUrl, ChapaCheckoutUrlValidator.trustedHosts(properties.getCheckoutTrustedHosts()))) {
                throw new ChapaInitializationException("Chapa returned an unsafe checkout URL", null, true);
            }
            // ============ PHASE 3a: short DB tx - record success ============
            inTxVoid(() -> recordInitializationSuccess(txRef, checkoutUrl, reservation));
            log.info("chapa.initialize complete requestId={} tx_ref={} sale={} amount={} currency={} mode={} phase=complete durationMs={}",
                    org.slf4j.MDC.get(com.inventory.backend.filter.RequestIdFilter.MDC_REQUEST_ID_KEY),
                    txRef, reservation.saleOrderNumber(), amount.toPlainString(), currency,
                    properties.effectiveMode(), elapsedMillis(startedAt));
            return new ChapaInitializationResult(txRef, checkoutUrl, reservation.saleOrderId(),
                    ChapaTransaction.Status.PENDING.name(),
                    amount.setScale(2, RoundingMode.HALF_UP).toPlainString(), currency, false,
                    reservation.expiresAt());
        } catch (ChapaApiException e) {
            log.warn("chapa.initialize rejected requestId={} tx_ref={} sale={} amount={} currency={} mode={} phase=provider_response providerStatus={} providerCode={} durationMs={}",
                    org.slf4j.MDC.get(com.inventory.backend.filter.RequestIdFilter.MDC_REQUEST_ID_KEY),
                    txRef, reservation.saleOrderNumber(), amount.toPlainString(), currency,
                    properties.effectiveMode(), e.getHttpStatus(), e.getProviderCode(), elapsedMillis(startedAt));
            inTxVoid(() -> recordInitializationRejected(txRef, reservation, e.getMessage()));
            throw new ChapaInitializationException("Chapa initialization was rejected", e, false, txRef);
        } catch (ChapaInitializationException e) {
            log.warn("chapa.initialize exception requestId={} tx_ref={} sale={} amount={} currency={} mode={} phase=provider_response category={} ambiguous={} durationMs={}",
                    org.slf4j.MDC.get(com.inventory.backend.filter.RequestIdFilter.MDC_REQUEST_ID_KEY),
                    txRef, reservation.saleOrderNumber(), amount.toPlainString(), currency,
                    properties.effectiveMode(), e.getCause() == null ? e.getClass().getSimpleName()
                            : e.getCause().getClass().getSimpleName(), e.isAmbiguous(), elapsedMillis(startedAt));
            if (e.isAmbiguous()) {
                inTxVoid(() -> recordInitializationAmbiguous(txRef, reservation, e.getMessage()));
                throw new ChapaInitializationException(e.getMessage(), e, true, txRef);
            }
            inTxVoid(() -> recordInitializationRejected(txRef, reservation, e.getMessage()));
            throw new ChapaInitializationException(e.getMessage(), e, false, txRef);
        } catch (ChapaException e) {
            log.error("chapa.initialize unexpected provider exception requestId={} tx_ref={} sale={} amount={} currency={} mode={} phase=provider_response category={} durationMs={}",
                    org.slf4j.MDC.get(com.inventory.backend.filter.RequestIdFilter.MDC_REQUEST_ID_KEY),
                    txRef, reservation.saleOrderNumber(), amount.toPlainString(), currency,
                    properties.effectiveMode(), e.getClass().getSimpleName(), elapsedMillis(startedAt));
            inTxVoid(() -> recordInitializationAmbiguous(txRef, reservation, e.getMessage()));
            throw new ChapaInitializationException("Chapa initialization outcome is unresolved", e, true, txRef);
        }
    }

    private static long elapsedMillis(long startedAt) {
        return java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
    }

    // ------------------------------------------------------------------
    // Phase 1 retry: a concurrent identical idempotency key may still be
    // initializing (PENDING row persisted, checkout URL not yet written).
    // ------------------------------------------------------------------

    private static final int INIT_IN_PROGRESS_MAX_ATTEMPTS = 40;
    private static final long INIT_IN_PROGRESS_BACKOFF_MS = 100;

    /**
     * Runs phase 1, retrying while another request with the same idempotency
     * key is between persisting its PENDING row and recording the provider
     * checkout URL.
     *
     * <p>The retry happens between transactions, never while holding the
     * SaleOrder lock: the in-flight request needs that same lock to write its
     * checkout URL, so waiting inside the lock would guarantee a timeout.
     */
    private Reservation reserveSlotWithRetry(ChapaInitializeCommand command, User actor, String tenant,
                                             BigDecimal amount, String currency, String key) {
        for (int attempt = 1; ; attempt++) {
            Reservation reservation = inTx(() ->
                    reserveSlot(command, actor, tenant, amount, currency, key));
            if (reservation != Reservation.RETRY_LATER) {
                return reservation;
            }
            if (attempt >= INIT_IN_PROGRESS_MAX_ATTEMPTS) {
                throw new ChapaInitializationException(
                        "Another checkout for this order is still being initialized; retry shortly",
                        null, true, null);
            }
            try {
                Thread.sleep(INIT_IN_PROGRESS_BACKOFF_MS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new ChapaPaymentException(
                        "Interrupted while waiting for checkout initialization", interrupted);
            }
        }
    }

    // ------------------------------------------------------------------
    // Phase 1: reserve slot (short transaction)
    // ------------------------------------------------------------------

    private Reservation reserveSlot(ChapaInitializeCommand command, User actor, String tenant,
                                    BigDecimal amount, String currency, String key) {
        SaleOrder sale = saleOrderRepository.findByIdForUpdate(command.saleOrderId())
                .orElseThrow(() -> new ChapaTransactionNotFoundException(
                        "Sale not found: id=" + command.saleOrderId()));
        requireSaleAccessible(actor, sale, tenant);
        assertSalePayable(sale);

        // ---- IDEMPOTENCY, checked AFTER authorization ----
        if (key != null) {
            List<ChapaTransaction> matches = chapaTransactionRepository
                    .findByTenantIdAndIdempotencyKey(tenant, key);
            for (ChapaTransaction t : matches) {
                if (t.getInitAmountSnapshot() != null && t.getInitAmountSnapshot().compareTo(amount) != 0) {
                    throw new ChapaPaymentException("Idempotency key reused with a different amount");
                }
                if (t.getCurrency() != null && !t.getCurrency().equalsIgnoreCase(currency)) {
                    throw new ChapaPaymentException("Idempotency key reused with a different currency");
                }
                if (!t.getSaleOrderId().equals(sale.getId())) {
                    throw new ChapaPaymentException("Idempotency key reused with a different sale");
                }
                if (t.getStatus() == ChapaTransaction.Status.PENDING) {
                    if (t.isInitializationAmbiguous()) {
                        throw new ChapaInitializationException(
                                "This checkout has an unresolved provider outcome and must be reconciled before retrying",
                                null, true, t.getTxRef());
                    }
                    if (t.getCheckoutUrl() == null || t.getCheckoutUrl().isBlank()) {
                        // Same key, still being initialized by another request:
                        // not an ambiguous outcome, just not finished yet.
                        return Reservation.RETRY_LATER;
                    }
                    return Reservation.duplicate(new ChapaInitializationResult(t.getTxRef(), t.getCheckoutUrl(),
                            String.valueOf(t.getSaleOrderId()), t.getStatus().name(),
                            t.getAmount().toPlainString(), t.getCurrency(), true, t.getReservationExpiresAt()));
                }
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

        // ---- customer details ----
        Customer customer = sale.getCustomer();
        String rawEmail = firstNonBlank(command.customerEmail(), customer == null ? null : customer.getEmail());
        String rawPhone = firstNonBlank(command.phoneNumber(), customer == null ? null : customer.getPhone());
        if (rawPhone == null && isLikelyEthiopianMobile(rawEmail)) {
            rawPhone = rawEmail;
            rawEmail = null;
        }
        String email = rawEmail;
        if (email != null && !email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw new ChapaPaymentException("Enter a valid customer email address or leave it blank.");
        }
        String[] name = splitName(customer == null ? sale.getCustomerName() : customer.getName());
        String firstName = firstNonBlank(command.firstName(), name[0]);
        String lastName = firstNonBlank(command.lastName(), name[1]);
        String normalizedPhone = normalizePhone(rawPhone);
        if (normalizedPhone == null && email == null) {
            throw new ChapaPaymentException(
                    "Customer phone number or email address is required for Chapa checkout.");
        }
        // Chapa's /v1/transaction/initialize contract requires an email field; for
        // walk-in checkouts with only a phone number, use a valid synthetic receipt address.
        String gatewayEmail = email != null ? email : ("pos." + normalizedPhone + "@receipt.stockflow.et");

        // Validate caller/customer details before touching reservation state.
        // Ensure temporary stock reservations are active for CHAPA POS orders
        // (supports retry after explicit provider rejection).
        LocalDateTime expiresAt = LocalDateTime.now().plusMinutes(reservationTtlMinutes());
        if (stockReservationService != null && "CHAPA".equalsIgnoreCase(sale.getPaymentMethod())) {
            stockReservationService.ensureActiveForRetry(sale, actor);
            LocalDateTime activeExpiry = stockReservationService.activeExpirationForSale(sale.getId());
            if (activeExpiry != null) {
                expiresAt = activeExpiry;
            }
        }

        // ---- server-generated unique, unpredictable transaction reference ----
        String txRef = generateTxRef();
        String actorName = actorName(actor);
        String branch = sale.getWarehouse() == null ? null : sale.getWarehouse().getName();

        // Associate or create a PENDING Payment attempt linked by externalReference=txRef
        attachOrCreatePendingPayment(sale, amount, txRef, actor);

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
        tx.setReservationExpiresAt(expiresAt);

        ChapaTransaction saved;
        try {
            saved = chapaTransactionRepository.saveAndFlush(tx);
        } catch (DataIntegrityViolationException e) {
            return recoverConcurrentDuplicate(tenant, sale.getId(), key, amount, currency, sale, actor);
        }

        return new Reservation(txRef, sale.getOrderNumber(), String.valueOf(sale.getId()),
                gatewayEmail, firstName, lastName, normalizedPhone, saved.getId(), actor, actorName,
                expiresAt, null);
    }

    private void attachOrCreatePendingPayment(SaleOrder sale, BigDecimal amount, String txRef, User actor) {
        Payment existingUnlinked = paymentRepository
                .findFirstBySaleOrderIdAndPaymentMethodAndStatusAndExternalReferenceIsNullOrderByIdAsc(
                        sale.getId(), FinanceService.PAYMENT_METHOD_CHAPA, Payment.STATUS_PENDING)
                .filter(p -> p.getAmount() != null && p.getAmount().compareTo(amount) == 0)
                .orElse(null);
        if (existingUnlinked != null) {
            existingUnlinked.setExternalReference(txRef);
            existingUnlinked.setNotes("Pending Chapa checkout tx_ref=" + txRef);
            paymentRepository.save(existingUnlinked);
            return;
        }
        Payment pending = Payment.builder()
                .reference("PAY-CHAPA-" + UUID.randomUUID())
                .orderReference(sale.getOrderNumber())
                .direction(Payment.DIRECTION_IN)
                .type(Payment.DIRECTION_IN)
                .partyType(Payment.PARTY_CUSTOMER)
                .customer(sale.getCustomer())
                .saleOrder(sale)
                .branch(sale.getBranch())
                .amount(amount)
                .paymentMethod(FinanceService.PAYMENT_METHOD_CHAPA)
                .status(Payment.STATUS_PENDING)
                .journalSynced(false)
                .transactionDate(LocalDateTime.now())
                .externalReference(txRef)
                .notes("Pending Chapa checkout tx_ref=" + txRef)
                .createdBy(actorName(actor))
                .createdByUser(actor)
                .build();
        paymentRepository.save(pending);
    }

    private Reservation recoverConcurrentDuplicate(String tenant, Long saleId, String key, BigDecimal amount,
                                                   String currency, SaleOrder sale, User actor) {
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
                if (t.getCheckoutUrl() == null || t.getCheckoutUrl().isBlank()) {
                    // The winning request has not written its checkout URL yet.
                    return Reservation.RETRY_LATER;
                }
                return Reservation.duplicate(new ChapaInitializationResult(t.getTxRef(), t.getCheckoutUrl(),
                        String.valueOf(t.getSaleOrderId()), t.getStatus().name(),
                        t.getAmount().toPlainString(), t.getCurrency(), true, t.getReservationExpiresAt()));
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
        Long saleOrderId = Long.valueOf(reservation.saleOrderId());
        saleOrderRepository.findByIdForUpdate(saleOrderId);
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

    /** EXPLICIT provider rejection / failed init: mark attempt FAILED, release stock reservation if no other pending attempt. */
    private void recordInitializationRejected(String txRef, Reservation reservation, String reason) {
        Long saleOrderId = Long.valueOf(reservation.saleOrderId());
        saleOrderRepository.findByIdForUpdate(saleOrderId);
        chapaTransactionRepository.findByTxRefForUpdate(txRef).ifPresent(tx -> {
            if (tx.getStatus() == ChapaTransaction.Status.PENDING) {
                tx.setStatus(ChapaTransaction.Status.FAILED);
            }
            tx.setInitializationFailedAt(LocalDateTime.now());
            tx.setInitializationAmbiguous(false);
            tx.setFailureReason(sanitize(reason));
            tx.setReservationExpiresAt(LocalDateTime.now());
            chapaTransactionRepository.save(tx);
            markLinkedPaymentFailed(tx.getSaleOrderId(), txRef, "Chapa initialization rejected: " + sanitize(reason));

            if (stockReservationService != null && !hasOtherActivePendingTx(tx.getSaleOrderId(), txRef)) {
                stockReservationService.releaseReservationsForSale(
                        tx.getSaleOrderId(),
                        StockReservation.STATUS_RELEASED,
                        "CHAPA_INIT_REJECTED",
                        "INIT_FAILURE",
                        reservation.actor());
            }

            auditLogService.log(reservation.actor() == null ? null : reservation.actor().getId(),
                    reservation.actorName(), "CHAPA_PAYMENT_INITIALIZATION_FAILED", "CHAPA_TRANSACTION",
                    String.valueOf(tx.getId()), "tx_ref=" + txRef + " reason=" + sanitize(reason));
        });
    }

    private void recordInitializationAmbiguous(String txRef, Reservation reservation, String reason) {
        Long saleOrderId = Long.valueOf(reservation.saleOrderId());
        saleOrderRepository.findByIdForUpdate(saleOrderId);
        chapaTransactionRepository.findByTxRefForUpdate(txRef).ifPresent(tx -> {
            tx.setInitializationAmbiguous(true);
            tx.setInitializationFailedAt(LocalDateTime.now());
            tx.setFailureReason(sanitize(reason));
            tx.setReservationExpiresAt(null);
            chapaTransactionRepository.save(tx);
            auditLogService.log(reservation.actor() == null ? null : reservation.actor().getId(),
                    reservation.actorName(), "CHAPA_PAYMENT_INITIALIZATION_AMBIGUOUS", "CHAPA_TRANSACTION",
                    String.valueOf(tx.getId()), "tx_ref=" + txRef + " reason=" + sanitize(reason));
        });
    }

    public ChapaVerificationResult reconcileAmbiguousInitialization(String txRef, String tenantId) {
        String tenant = tenantId == null || tenantId.isBlank() ? "default" : tenantId;
        return TenantContext.callAs(tenant, () ->
                verifyAndSettle(txRef, null, "system-reconcile", tenant, "reconcile"));
    }

    /**
     * Reconciles a checkout when the user requests cancellation from POS/UI.
     * Never trusts client cancellation blindly: checks Chapa first, settles if
     * Chapa reports success, releases if Chapa confirms failure/cancellation or
     * if checkout was never initialized at Chapa.
     */
    public ChapaVerificationResult cancelPendingCheckout(String txRef, User actor, String actorName, String tenantId) {
        requireEnabled();
        if (txRef == null || txRef.isBlank()) {
            throw new ChapaTransactionNotFoundException("A transaction reference is required");
        }
        String tenant = tenantId == null || tenantId.isBlank() ? "default" : tenantId;
        return TenantContext.callAs(tenant, () -> cancelPendingCheckoutInTenant(txRef, actor, actorName, tenant));
    }

    private ChapaVerificationResult cancelPendingCheckoutInTenant(String txRef, User actor, String actorName, String tenant) {
        ChapaTransaction peek = inTx(() -> {
            ChapaTransaction tx = chapaTransactionRepository.findByTxRef(txRef)
                    .orElseThrow(() -> new ChapaTransactionNotFoundException("Unknown transaction reference"));
            if (!tenant.equals(tx.getTenantId())) {
                throw new ChapaAccessDeniedException("Transaction does not belong to this tenant");
            }
            SaleOrder sale = saleOrderRepository.findByIdForUpdate(tx.getSaleOrderId())
                    .orElseThrow(() -> new ChapaTransactionNotFoundException("Sale not found for transaction"));
            if (actor != null) {
                requireSaleAccessible(actor, sale, tenant);
            }
            return tx;
        });

        if (peek.getStatus() == ChapaTransaction.Status.COMPLETED
                || peek.getStatus() == ChapaTransaction.Status.FAILED
                || peek.getStatus() == ChapaTransaction.Status.CANCELLED
                || peek.getStatus() == ChapaTransaction.Status.EXPIRED) {
            return verifyAndSettle(txRef, actor, actorName, tenant, "cancel");
        }

        // If never initialized at Chapa (and not ambiguous), cancel safely without calling Chapa
        if (peek.getCheckoutUrl() == null && !peek.isInitializationAmbiguous()) {
            return inTx(() -> forceCancelUninitialized(txRef, actor, tenant));
        }

        // Reconcile with Chapa server-to-server first (Scenario 7C)
        try {
            ChapaVerificationResult verified = verifyAndSettle(txRef, actor, actorName, tenant, "cancel");
            if (verified.status() != ChapaTransaction.Status.PENDING) {
                return verified;
            }
        } catch (ChapaVerificationUnavailableException e) {
            // If Chapa returns 4xx for an unstarted checkout whose reservation has expired, check expiry
            return inTx(() -> cancelOnlyIfExpiredOrReportPending(txRef, actor, tenant, e.getMessage()));
        }

        return inTx(() -> cancelOnlyIfExpiredOrReportPending(txRef, actor, tenant, null));
    }

    private ChapaVerificationResult forceCancelUninitialized(String txRef, User actor, String tenant) {
        ChapaTransaction peek = chapaTransactionRepository.findByTxRef(txRef)
                .orElseThrow(() -> new ChapaTransactionNotFoundException("Unknown transaction reference"));
        SaleOrder sale = saleOrderRepository.findByIdForUpdate(peek.getSaleOrderId())
                .orElseThrow(() -> new ChapaTransactionNotFoundException("Sale not found for transaction"));
        ChapaTransaction tx = chapaTransactionRepository.findByTxRefForUpdate(txRef)
                .orElseThrow(() -> new ChapaTransactionNotFoundException("Unknown transaction reference"));
        if (actor != null) {
            requireSaleAccessible(actor, sale, tenant);
        }
        if (tx.getStatus() == ChapaTransaction.Status.COMPLETED) {
            BigDecimal paid = nz(paymentRepository.sumCompletedForSale(sale.getId()));
            return ChapaVerificationResult.of(tx, true, true, "Payment already completed; cannot cancel",
                    paid, saleTotal(sale).subtract(paid), sale.getPaymentStatus());
        }
        tx.setStatus(ChapaTransaction.Status.CANCELLED);
        tx.setFailureReason("Cancelled by cashier before Chapa checkout initialization");
        chapaTransactionRepository.save(tx);
        markLinkedPaymentFailed(sale.getId(), txRef, "Cancelled before Chapa checkout initialization");
        if (stockReservationService != null && !hasOtherActivePendingTx(sale.getId(), txRef)) {
            stockReservationService.releaseReservationsForSale(
                    sale.getId(), StockReservation.STATUS_RELEASED, "CHAPA_CANCELLED", "CANCEL_API", actor);
        }
        cancelPendingChapaSaleIfUnpaid(sale);
        BigDecimal paid = nz(paymentRepository.sumCompletedForSale(sale.getId()));
        return ChapaVerificationResult.of(tx, false, false, "Pending checkout cancelled and stock released",
                paid, saleTotal(sale).subtract(paid), sale.getPaymentStatus());
    }

    private ChapaVerificationResult cancelOnlyIfExpiredOrReportPending(String txRef, User actor, String tenant, String verifyNote) {
        ChapaTransaction peek = chapaTransactionRepository.findByTxRef(txRef)
                .orElseThrow(() -> new ChapaTransactionNotFoundException("Unknown transaction reference"));
        SaleOrder sale = saleOrderRepository.findByIdForUpdate(peek.getSaleOrderId())
                .orElseThrow(() -> new ChapaTransactionNotFoundException("Sale not found for transaction"));
        ChapaTransaction tx = chapaTransactionRepository.findByTxRefForUpdate(txRef)
                .orElseThrow(() -> new ChapaTransactionNotFoundException("Unknown transaction reference"));
        if (actor != null) {
            requireSaleAccessible(actor, sale, tenant);
        }
        LocalDateTime now = LocalDateTime.now();
        boolean expired = tx.getReservationExpiresAt() != null && tx.getReservationExpiresAt().isBefore(now)
                && !tx.isInitializationAmbiguous();
        if (expired && tx.getStatus() == ChapaTransaction.Status.PENDING) {
            tx.setStatus(ChapaTransaction.Status.EXPIRED);
            tx.setFailureReason("Expired checkout cancelled; stock reservation released");
            chapaTransactionRepository.save(tx);
            markLinkedPaymentFailed(sale.getId(), txRef, "Checkout expired");
            if (stockReservationService != null && !hasOtherActivePendingTx(sale.getId(), txRef)) {
                stockReservationService.releaseReservationsForSale(
                        sale.getId(), StockReservation.STATUS_EXPIRED, "CHAPA_EXPIRED", "CANCEL_API", actor);
            }
            cancelPendingChapaSaleIfUnpaid(sale);
            BigDecimal paid = nz(paymentRepository.sumCompletedForSale(sale.getId()));
            return ChapaVerificationResult.of(tx, false, false, "Expired checkout released",
                    paid, saleTotal(sale).subtract(paid), sale.getPaymentStatus());
        }
        BigDecimal paid = nz(paymentRepository.sumCompletedForSale(sale.getId()));
        String msg = verifyNote != null
                ? "Checkout is still awaiting Chapa confirmation; reservation remains held until provider confirms failure or expiry."
                : "Chapa still reports payment pending; reservation remains held until payment completes, fails, or expires.";
        return ChapaVerificationResult.of(tx, false, false, msg,
                paid, saleTotal(sale).subtract(paid), sale.getPaymentStatus());
    }

    /**
     * Reclaims expired stock reservations and expired pending Chapa checkouts
     * across all tenants. Safe under concurrent execution across multiple instances.
     */
    public int reclaimExpiredReservations() {
        LocalDateTime now = LocalDateTime.now();
        Set<String> tenants = new LinkedHashSet<>();
        tenants.add("default");
        if (organizationRepository != null) {
            for (Organization org : organizationRepository.findAll()) {
                if (org.getTenantId() != null && !org.getTenantId().isBlank()) {
                    tenants.add(org.getTenantId());
                }
            }
        }

        int totalReclaimed = 0;
        for (String tenantId : tenants) {
            totalReclaimed += TenantContext.callAs(tenantId, () -> reclaimExpiredInTenant(tenantId, now));
        }
        return totalReclaimed;
    }

    private int reclaimExpiredInTenant(String tenantId, LocalDateTime now) {
        Set<Long> candidateSaleIds = new LinkedHashSet<>();
        if (stockReservationRepository != null) {
            candidateSaleIds.addAll(stockReservationRepository.findExpiredActiveSaleOrderIds(now));
        }
        for (ChapaTransaction expiredTx : chapaTransactionRepository.findExpiredPendingForTenant(tenantId, now)) {
            if (expiredTx.getSaleOrderId() != null) {
                candidateSaleIds.add(expiredTx.getSaleOrderId());
            }
        }

        int reclaimed = 0;
        for (Long saleOrderId : candidateSaleIds) {
            try {
                reclaimed += inRequiresNewTx(() -> reclaimExpiredForSale(saleOrderId, now));
            } catch (Exception e) {
                log.error("chapa.reclaim failed for tenant={} saleOrderId={}: {}",
                        tenantId, saleOrderId, e.getMessage(), e);
            }
        }

        if (stockReservationRepository != null) {
            try {
                reclaimed += inRequiresNewTx(() -> reclaimOrphanReservations(now));
            } catch (Exception e) {
                log.error("chapa.reclaim failed for orphan reservations in tenant={}: {}",
                        tenantId, e.getMessage(), e);
            }
        }
        return reclaimed;
    }

    private int reclaimExpiredForSale(Long saleOrderId, LocalDateTime now) {
        SaleOrder sale = saleOrderRepository.findByIdForUpdate(saleOrderId).orElse(null);
        if (sale == null) {
            return 0;
        }
        List<ChapaTransaction> txs = chapaTransactionRepository.findBySaleOrderIdForUpdate(saleOrderId);
        BigDecimal completedPaid = nz(paymentRepository.sumCompletedForSale(saleOrderId));

        boolean hasCompletedOrAmbiguous = completedPaid.signum() > 0
                || "PAID".equalsIgnoreCase(sale.getPaymentStatus())
                || txs.stream().anyMatch(t ->
                        t.getStatus() == ChapaTransaction.Status.COMPLETED
                                || t.isInitializationAmbiguous());
        if (hasCompletedOrAmbiguous) {
            return 0;
        }

        int count = 0;
        boolean anyTxStillActiveNonExpired = false;
        for (ChapaTransaction tx : txs) {
            if (tx.getStatus() == ChapaTransaction.Status.PENDING) {
                if (tx.getReservationExpiresAt() != null && tx.getReservationExpiresAt().isBefore(now)) {
                    tx.setStatus(ChapaTransaction.Status.EXPIRED);
                    tx.setFailureReason("Reservation expired; abandoned checkout reclaimed");
                    chapaTransactionRepository.save(tx);
                    markLinkedPaymentFailed(saleOrderId, tx.getTxRef(), "Reservation expired");
                    count++;
                } else {
                    anyTxStillActiveNonExpired = true;
                }
            }
        }

        if (anyTxStillActiveNonExpired) {
            return count;
        }

        int releasedRes = 0;
        if (stockReservationService != null && stockReservationRepository != null) {
            List<StockReservation> activeRes = stockReservationRepository
                    .findBySaleOrderIdAndStatusForUpdate(saleOrderId, StockReservation.STATUS_ACTIVE);
            boolean allExpired = !activeRes.isEmpty() && activeRes.stream()
                    .allMatch(sr -> sr.getExpiresAt() != null && sr.getExpiresAt().isBefore(now));
            if (allExpired) {
                releasedRes = stockReservationService.releaseReservationsForSale(
                        saleOrderId,
                        StockReservation.STATUS_EXPIRED,
                        "RESERVATION_EXPIRED",
                        "SCHEDULER",
                        null);
                count += releasedRes;
            }
        }

        if (count > 0 || releasedRes > 0) {
            markAnyPendingChapaPaymentsFailed(saleOrderId, "Reservation expired");
            cancelPendingChapaSaleIfUnpaid(sale);
            auditLogService.log(null, "system-scheduler",
                    "CHAPA_RESERVATION_EXPIRED", "SALE", String.valueOf(saleOrderId),
                    "Expired reservations/checkouts released for sale " + sale.getOrderNumber());
        }
        return count;
    }

    private int reclaimOrphanReservations(LocalDateTime now) {
        List<StockReservation> orphans = stockReservationRepository.findExpiredOrphanActiveReservations(now);
        int count = 0;
        for (StockReservation sr : orphans) {
            sr.setStatus(StockReservation.STATUS_EXPIRED);
            sr.setReleasedAt(now);
            sr.setReleaseReason("RESERVATION_EXPIRED");
            sr.setReleaseSource("SCHEDULER");
            stockReservationRepository.save(sr);
            count++;
        }
        return count;
    }

    // ------------------------------------------------------------------
    // small transaction helpers (no locks held across external HTTP)
    // ------------------------------------------------------------------

    private <T> T inTx(java.util.function.Supplier<T> work) {
        if (transactionTemplate == null) return work.get();
        return transactionTemplate.execute(status -> work.get());
    }

    private void inTxVoid(Runnable work) {
        if (transactionTemplate == null) { work.run(); return; }
        transactionTemplate.executeWithoutResult(status -> work.run());
    }

    private <T> T inRequiresNewTx(java.util.function.Supplier<T> work) {
        if (requiresNewTemplate == null) return work.get();
        return requiresNewTemplate.execute(status -> work.get());
    }

    private record Reservation(String txRef, String saleOrderNumber, String saleOrderId,
                               String email, String firstName, String lastName, String phone,
                               Long chapaTransactionId, User actor, String actorName,
                               LocalDateTime expiresAt, ChapaInitializationResult duplicateResult) {

        /** Sentinel: a concurrent request holds the key but has not written its checkout URL yet. */
        static final Reservation RETRY_LATER = new Reservation(
                null, null, null, null, null, null, null, null, null, null, null, null);

        static Reservation duplicate(ChapaInitializationResult result) {
            return new Reservation(null, null, null, null, null, null, null, null, null, null, null, result);
        }
    }

    // ------------------------------------------------------------------
    // Verification (server-side; never trust browser params or webhook fields)
    // ------------------------------------------------------------------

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
            return snapshot.result();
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

    private record VerifySnapshot(Long saleOrderId, BigDecimal amount, String currency,
                                  String tenantId, ChapaVerificationResult result) {
    }

    private VerifySnapshot prepareVerification(String txRef, User actor, String tenant, String source) {
        ChapaTransaction tx = chapaTransactionRepository.findByTxRef(txRef)
                .orElseThrow(() -> new ChapaTransactionNotFoundException("Unknown transaction reference"));
        if (!tenant.equals(tx.getTenantId())) {
            throw new ChapaAccessDeniedException("Transaction does not belong to this tenant");
        }

        // Strict lock order: SaleOrder FIRST, then ChapaTransaction
        SaleOrder sale = saleOrderRepository.findByIdForUpdate(tx.getSaleOrderId()).orElse(null);
        ChapaTransaction locked = chapaTransactionRepository.findByTxRefForUpdate(txRef)
                .orElseThrow(() -> new ChapaTransactionNotFoundException("Unknown transaction reference"));

        if (locked.getStatus() == ChapaTransaction.Status.COMPLETED) {
            BigDecimal paid = nz(paymentRepository.sumCompletedForSale(locked.getSaleOrderId()));
            BigDecimal total = sale != null ? saleTotal(sale) : saleTotal(locked.getSaleOrderId());
            return new VerifySnapshot(null, null, null, null,
                    ChapaVerificationResult.of(locked, true, true,
                            "Transaction already verified; not credited again",
                            paid, total.subtract(paid),
                            sale != null ? sale.getPaymentStatus() : salePaymentStatus(locked.getSaleOrderId())));
        }
        // NOTE: If a transaction was previously marked EXPIRED by the scheduler, and Chapa
        // is now reporting its final status (late payment recovery Scenario 7E), we ONLY
        // short-circuit FAILED/CANCELLED, OR EXPIRED if it is NOT a late verification from
        // webhook/return/reconcile! Wait: existing test `verify_alreadyCompleted` checks COMPLETED,
        // and Scenario 7E specifically requires detecting late payment after expiration!
        if (locked.getStatus() == ChapaTransaction.Status.FAILED
                || locked.getStatus() == ChapaTransaction.Status.CANCELLED) {
            BigDecimal paid = nz(paymentRepository.sumCompletedForSale(locked.getSaleOrderId()));
            BigDecimal total = sale != null ? saleTotal(sale) : saleTotal(locked.getSaleOrderId());
            return new VerifySnapshot(null, null, null, null,
                    ChapaVerificationResult.of(locked, false, true,
                            "Transaction is " + locked.getStatus() + "; no payment recorded",
                            paid, total.subtract(paid),
                            sale != null ? sale.getPaymentStatus() : salePaymentStatus(locked.getSaleOrderId())));
        }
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
            tx.setFailureReason(sanitize(reason));
            chapaTransactionRepository.save(tx);
        });
    }

    private ChapaVerificationResult applyVerification(String txRef, VerifySnapshot snapshot,
                                                       ChapaVerifyResponse verification, User actor,
                                                       String tenant, String settledBy, String source) {
        // Strict lock order: SaleOrder FIRST, then ChapaTransaction
        SaleOrder sale = saleOrderRepository.findByIdForUpdate(snapshot.saleOrderId()).orElse(null);
        ChapaTransaction tx = chapaTransactionRepository.findByTxRefForUpdate(txRef)
                .orElseThrow(() -> new ChapaTransactionNotFoundException("Unknown transaction reference"));

        if (tx.getStatus() == ChapaTransaction.Status.COMPLETED) {
            BigDecimal paid = nz(paymentRepository.sumCompletedForSale(tx.getSaleOrderId()));
            BigDecimal total = sale != null ? saleTotal(sale) : saleTotal(tx.getSaleOrderId());
            return ChapaVerificationResult.of(tx, true, true, "Transaction already verified; not credited again",
                    paid, total.subtract(paid),
                    sale != null ? sale.getPaymentStatus() : salePaymentStatus(tx.getSaleOrderId()));
        }
        if (tx.getStatus() == ChapaTransaction.Status.FAILED
                || tx.getStatus() == ChapaTransaction.Status.CANCELLED) {
            BigDecimal paid = nz(paymentRepository.sumCompletedForSale(tx.getSaleOrderId()));
            BigDecimal total = sale != null ? saleTotal(sale) : saleTotal(tx.getSaleOrderId());
            return ChapaVerificationResult.of(tx, false, true,
                    "Transaction is " + tx.getStatus() + "; no payment recorded",
                    paid, total.subtract(paid),
                    sale != null ? sale.getPaymentStatus() : salePaymentStatus(tx.getSaleOrderId()));
        }
        if (!tenant.equals(tx.getTenantId())) {
            throw new ChapaAccessDeniedException("Transaction does not belong to this tenant");
        }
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

        boolean lateRecoveryFromExpired = tx.getStatus() == ChapaTransaction.Status.EXPIRED
                && external == ChapaTransaction.Status.COMPLETED;

        if (!lateRecoveryFromExpired && !ChapaStatusMapper.isLegalTransition(tx.getStatus(), external)) {
            if (tx.getStatus() == ChapaTransaction.Status.EXPIRED) {
                BigDecimal paid = nz(paymentRepository.sumCompletedForSale(tx.getSaleOrderId()));
                return ChapaVerificationResult.of(tx, false, true,
                        "Transaction is EXPIRED; no payment recorded",
                        paid, saleTotal(sale).subtract(paid), sale.getPaymentStatus());
            }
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
            if (external == ChapaTransaction.Status.FAILED
                    || external == ChapaTransaction.Status.CANCELLED
                    || external == ChapaTransaction.Status.EXPIRED) {
                tx.setInitializationAmbiguous(false);
                markLinkedPaymentFailed(sale.getId(), txRef, "Chapa status=" + external);
                if (!hasOtherActivePendingTx(sale.getId(), txRef)
                        && nz(paymentRepository.sumCompletedForSale(sale.getId())).signum() == 0) {
                    if (stockReservationService != null) {
                        String resTarget = external == ChapaTransaction.Status.EXPIRED
                                ? StockReservation.STATUS_EXPIRED : StockReservation.STATUS_RELEASED;
                        stockReservationService.releaseReservationsForSale(
                                sale.getId(), resTarget, "CHAPA_" + external.name(), source, actor);
                    }
                    cancelPendingChapaSaleIfUnpaid(sale);
                }
            }
            chapaTransactionRepository.save(tx);
            String msg = switch (external) {
                case FAILED -> "Payment failed at Chapa; no payment recorded";
                case CANCELLED -> "Payment cancelled; no payment recorded";
                case EXPIRED -> "Payment expired; no payment recorded";
                case UNKNOWN -> "Unknown transaction status; no payment recorded; safe retry";
                case PENDING -> "Payment still pending at Chapa; no payment recorded; safe retry";
                case COMPLETED -> "Payment completed";
            };
            BigDecimal paid = nz(paymentRepository.sumCompletedForSale(tx.getSaleOrderId()));
            return ChapaVerificationResult.of(tx, false, false, msg, paid,
                    saleTotal(sale).subtract(paid), sale.getPaymentStatus());
        }

        return settleCompleted(tx, sale, settledBy, actor, source);
    }

    private ChapaVerificationResult settleCompleted(ChapaTransaction tx, SaleOrder sale,
                                                    String settledBy, User actor, String source) {
        BigDecimal completed = nz(paymentRepository.sumCompletedForSale(sale.getId()));
        BigDecimal outstanding = nz(sale.getFinalAmount()).subtract(completed);
        if (tx.getAmount().compareTo(outstanding) > 0) {
            tx.setFailureReason(sanitize("Insufficient outstanding at settlement; manual review required"));
            chapaTransactionRepository.save(tx);
            log.error("chapa.settle blocked tx_ref={} amount={} outstanding={}",
                    tx.getTxRef(), tx.getAmount(), outstanding);
            return ChapaVerificationResult.of(tx, false, false, tx.getFailureReason(),
                    completed, outstanding, sale.getPaymentStatus());
        }

        // Convert stock reservation to permanent inventory deduction (or detect late expiry shortfall)
        StockReservationService.ConsumptionOutcome stockOutcome = stockReservationService == null
                ? StockReservationService.ConsumptionOutcome.NO_RESERVATIONS
                : stockReservationService.consumeReservationsForSale(sale, actor, source);

        if (stockOutcome == StockReservationService.ConsumptionOutcome.STOCK_UNAVAILABLE) {
            // Scenario 7E: payment succeeded after reservation expired & stock is gone.
            // Never create negative stock or mark the unfulfilled order PAID.
            String note = "Payment verified after reservation expiration; required stock is unavailable. Refund or manual resolution required.";
            Payment reconciliationPayment = financeService.recordPaymentForReconciliation(
                    sale.getId(),
                    tx.getAmount(),
                    tx.getTxRef(),
                    "Late Chapa payment (stock unavailable) tx_ref=" + tx.getTxRef(),
                    actor);
            tx.setStatus(ChapaTransaction.Status.COMPLETED);
            tx.setInitializationAmbiguous(false);
            tx.setPaymentId(reconciliationPayment.getId());
            tx.setSettledBy(settledBy);
            tx.setSettledAt(LocalDateTime.now());
            tx.setReconciliationRequired(true);
            tx.setReconciliationNote(note);
            chapaTransactionRepository.save(tx);

            auditLogService.log(actor == null ? null : actor.getId(), settledBy,
                    "CHAPA_LATE_PAYMENT_RECONCILIATION_REQUIRED", "CHAPA_TRANSACTION", String.valueOf(tx.getId()),
                    "tx_ref=" + tx.getTxRef() + " payment=" + reconciliationPayment.getId()
                            + " sale=" + sale.getOrderNumber() + " reason=" + note);

            BigDecimal paid = nz(paymentRepository.sumCompletedForSale(sale.getId()));
            BigDecimal total = saleTotal(sale);
            return ChapaVerificationResult.of(tx, true, false, note,
                    paid, total.subtract(paid).max(BigDecimal.ZERO), salePaymentStatus(sale));
        }

        // If a late payment succeeded and stock WAS re-reserved & consumed, restore sale from CANCELLED -> PENDING before settlement
        if (stockOutcome == StockReservationService.ConsumptionOutcome.RE_RESERVED_AND_CONSUMED
                && "CANCELLED".equalsIgnoreCase(sale.getStatus())) {
            sale.setStatus("PENDING");
            saleOrderRepository.save(sale);
        }

        Payment payment;
        try {
            payment = financeService.recordSalePayment(
                    sale.getId(),
                    tx.getAmount(),
                    FinanceService.PAYMENT_METHOD_CHAPA,
                    tx.getTxRef(),
                    "Chapa payment tx_ref=" + tx.getTxRef()
                            + (tx.getChapaReference() == null ? "" : " chapa_ref=" + tx.getChapaReference()));
        } catch (IllegalArgumentException e) {
            tx.setFailureReason(sanitize(e.getMessage()));
            chapaTransactionRepository.save(tx);
            log.error("chapa.settle rejected tx_ref={} reason={}", tx.getTxRef(), e.getMessage());
            BigDecimal paid = nz(paymentRepository.sumCompletedForSale(sale.getId()));
            return ChapaVerificationResult.of(tx, false, false, tx.getFailureReason(),
                    paid, saleTotal(sale).subtract(paid), sale.getPaymentStatus());
        }

        tx.setStatus(ChapaTransaction.Status.COMPLETED);
        tx.setInitializationAmbiguous(false);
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

    private void markLinkedPaymentFailed(Long saleOrderId, String txRef, String note) {
        if (saleOrderId == null || txRef == null) {
            return;
        }
        paymentRepository.findFirstBySaleOrderIdAndExternalReference(saleOrderId, txRef)
                .filter(p -> Payment.STATUS_PENDING.equals(p.getStatus()))
                .ifPresent(p -> {
                    p.setStatus(Payment.STATUS_FAILED);
                    if (note != null) {
                        p.setNotes(note);
                    }
                    paymentRepository.save(p);
                });
    }

    private void markAnyPendingChapaPaymentsFailed(Long saleOrderId, String note) {
        for (Payment p : paymentRepository.findBySaleOrderIdAndStatusOrderByIdAsc(saleOrderId, Payment.STATUS_PENDING)) {
            if (FinanceService.PAYMENT_METHOD_CHAPA.equalsIgnoreCase(p.getPaymentMethod())) {
                p.setStatus(Payment.STATUS_FAILED);
                if (note != null) {
                    p.setNotes(note);
                }
                paymentRepository.save(p);
            }
        }
    }

    private void cancelPendingChapaSaleIfUnpaid(SaleOrder sale) {
        if (sale != null
                && "CHAPA".equalsIgnoreCase(sale.getPaymentMethod())
                && "PENDING".equalsIgnoreCase(sale.getStatus())
                && nz(paymentRepository.sumCompletedForSale(sale.getId())).signum() == 0) {
            sale.setStatus("CANCELLED");
            sale.setPaymentStatus("UNPAID");
            saleOrderRepository.save(sale);
        }
    }

    private boolean hasOtherActivePendingTx(Long saleOrderId, String currentTxRef) {
        return chapaTransactionRepository.findBySaleOrderIdAndStatus(saleOrderId, ChapaTransaction.Status.PENDING)
                .stream()
                .anyMatch(t -> !t.getTxRef().equals(currentTxRef));
    }

    // ------------------------------------------------------------------
    // Webhook (public endpoint; authenticity via signature + server re-verification)
    // ------------------------------------------------------------------

    public ChapaVerificationResult verifyAndSettleForSystem(String txRef, String actorName, String source) {
        // Resolve tenant before establishing TenantContext; system-initiated
        // reconciliation has no authenticated user, so TenantContext defaults
        // to "default" which would cause @TenantId filtering to miss
        // non-default tenants.
        String tenantId = chapaTransactionRepository.findTenantIdByTxRef(txRef)
                .orElseThrow(() -> new ChapaTransactionNotFoundException("Unknown transaction reference"));
        return TenantContext.callAs(tenantId, () ->
                verifyAndSettle(txRef, null, actorName, tenantId, source));
    }

    public ChapaWebhookResult processWebhook(ChapaWebhookPayload payload, String eventKey) {
        if (payload == null) {
            return ChapaWebhookResult.ignored("empty payload");
        }
        if (payload.isPayout()) {
            recordWebhookEvent(eventKey, payload, ChapaWebhookEvent.ProcessingStatus.PROCESSED, null);
            return ChapaWebhookResult.ignored("payout events are not customer payments");
        }

        String txRef = payload.txRef();

        // Resolve tenant from the transaction BEFORE establishing TenantContext.
        // Webhook is public (no JWT); TenantContext defaults to "default" which
        // would cause Hibernate @TenantId filtering to miss non-default tenants.
        String tenantId = txRef == null || txRef.isBlank() ? null
                : chapaTransactionRepository.findTenantIdByTxRef(txRef).orElse(null);

        if (chapaWebhookEventRepository.existsByEventKey(eventKey)) {
            if (tenantId != null) {
                TenantContext.runAs(tenantId, () -> markWebhookOnTransaction(
                        txRef, eventKey, ChapaTransactionStatus.DUPLICATE_WEBHOOK, null));
            }
            return ChapaWebhookResult.duplicateEvent();
        }

        ChapaWebhookEvent event = new ChapaWebhookEvent();
        event.setEventKey(eventKey);
        event.setEventType(payload.event());
        event.setTxRef(txRef);
        event.setProcessingStatus(ChapaWebhookEvent.ProcessingStatus.RECEIVED);
        event.setPayloadSummary(sanitizedSummary(payload));

        if (txRef == null || txRef.isBlank()) {
            event.setProcessingStatus(ChapaWebhookEvent.ProcessingStatus.PROCESSED);
            event.setProcessedAt(LocalDateTime.now());
            chapaWebhookEventRepository.save(event);
            return ChapaWebhookResult.ignored("no tx_ref");
        }
        if (tenantId == null) {
            event.setProcessingStatus(ChapaWebhookEvent.ProcessingStatus.PROCESSED);
            event.setProcessedAt(LocalDateTime.now());
            chapaWebhookEventRepository.save(event);
            return ChapaWebhookResult.ignored("unknown tx_ref");
        }

        return TenantContext.callAs(tenantId, () -> processWebhookInTenant(
                payload, eventKey, event, txRef));
    }

    /**
     * Processes a webhook inside the resolved tenant context. Hibernate
     * {@code @TenantId} filtering on {@link ChapaTransaction} is active here,
     * so all queries are automatically scoped to the correct tenant.
     */
    private ChapaWebhookResult processWebhookInTenant(ChapaWebhookPayload payload, String eventKey,
                                                      ChapaWebhookEvent event, String txRef) {
        final ChapaWebhookEvent saved;
        try {
            saved = chapaWebhookEventRepository.saveAndFlush(event);
        } catch (DataIntegrityViolationException e) {
            // A concurrent delivery persisted the same event key first.
            markWebhookOnTransaction(txRef, eventKey, ChapaTransactionStatus.DUPLICATE_WEBHOOK, null);
            return ChapaWebhookResult.duplicateEvent();
        }
        return processSavedWebhookEvent(payload, eventKey, saved, txRef);
    }

    private ChapaWebhookResult processSavedWebhookEvent(ChapaWebhookPayload payload, String eventKey,
                                                        ChapaWebhookEvent event, String txRef) {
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
            event.setProcessingStatus(ChapaWebhookEvent.ProcessingStatus.ERROR);
            event.setError(sanitize(e.getMessage()));
            event.setProcessedAt(LocalDateTime.now());
            chapaWebhookEventRepository.save(event);
            markWebhookOnTransaction(txRef, eventKey, ChapaTransactionStatus.WEBHOOK_ERROR, sanitize(e.getMessage()));
            chapaWebhookEventRepository.delete(event);
            chapaWebhookEventRepository.flush();
            throw e;
        } catch (ChapaException e) {
            event.setProcessingStatus(ChapaWebhookEvent.ProcessingStatus.ERROR);
            event.setError(sanitize(e.getMessage()));
            event.setProcessedAt(LocalDateTime.now());
            chapaWebhookEventRepository.save(event);
            markWebhookOnTransaction(txRef, eventKey, ChapaTransactionStatus.WEBHOOK_ERROR, sanitize(e.getMessage()));
            return ChapaWebhookResult.failed(sanitize(e.getMessage()));
        }
    }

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

    public ChapaTransaction getTransaction(String txRef, String tenantId) {
        ChapaTransaction tx = chapaTransactionRepository.findByTxRef(txRef)
                .orElseThrow(() -> new ChapaTransactionNotFoundException("Unknown transaction reference"));
        String tenant = tenantId == null || tenantId.isBlank() ? "default" : tenantId;
        if (!tenant.equals(tx.getTenantId())) {
            throw new ChapaAccessDeniedException("Transaction does not belong to this tenant");
        }
        return tx;
    }

    public List<ChapaTransaction> listForSale(Long saleOrderId, String tenantId) {
        String tenant = tenantId == null || tenantId.isBlank() ? "default" : tenantId;
        return chapaTransactionRepository.findBySaleOrderIdAndStatus(saleOrderId, ChapaTransaction.Status.PENDING)
                .stream().filter(t -> tenant.equals(t.getTenantId())).toList();
    }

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
        normalizedAmount(command.amount());
    }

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

    public void requireSaleAccessible(User actor, SaleOrder sale, String tenant) {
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
            return true;
        }
        String warehouseName = warehouse.getName();
        String warehouseId = String.valueOf(warehouse.getId());
        return eq(assignedWarehouse, warehouseName) || eq(assignedBranch, warehouseName)
                || eq(assignedWarehouse, warehouseId) || eq(assignedBranch, warehouseId);
    }

    public boolean hasAuthority(User actor, String authority) {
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
            return new String[]{trimmed, null};
        }
        return new String[]{trimmed.substring(0, idx), trimmed.substring(idx + 1)};
    }

    static boolean isLikelyEthiopianMobile(String value) {
        if (value == null || value.isBlank() || value.contains("@")) {
            return false;
        }
        String digits = value.trim().replaceAll("[\\s()\\-]", "");
        if (digits.startsWith("+")) {
            digits = digits.substring(1);
        }
        if (digits.startsWith("251") && digits.length() == 12) {
            digits = "0" + digits.substring(3);
        }
        return digits.matches("0[79]\\d{8}");
    }

    static String normalizePhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        String value = phone.trim();
        String digits = value.replaceAll("[\\s()\\-]", "");
        if (digits.startsWith("+")) {
            digits = digits.substring(1);
        }
        if (digits.startsWith("251") && digits.length() == 12) {
            digits = "0" + digits.substring(3);
        }
        if (!digits.matches("0[79]\\d{8}")) {
            throw new ChapaPaymentException(
                    "Enter a valid Ethiopian mobile number: 09XXXXXXXX, 07XXXXXXXX, or +251 followed by 9/7XXXXXXXX.");
        }
        // Chapa's hosted-checkout contract documents the local 10-digit form.
        return digits;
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

    public static String sanitize(String message) {
        if (message == null) return null;
        String cleaned = message
                .replaceAll("(?i)CHASECK[_A-Za-z0-9-]*", "[REDACTED]")
                .replaceAll("(?i)Bearer\\s+\\S+", "Bearer [REDACTED]")
                .replaceAll("(?i)(secret|key|token)\\s*[:=]\\s*\\S+", "$1=[REDACTED]");
        return cleaned.length() > 480 ? cleaned.substring(0, 480) : cleaned;
    }

    public static String currentActorName() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getName() == null || "anonymousUser".equals(auth.getName())) {
            return "system";
        }
        return auth.getName();
    }

    public static String currentTenant() {
        return TenantContext.getCurrentTenantId();
    }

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
