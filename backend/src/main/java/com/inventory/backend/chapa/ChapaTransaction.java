package com.inventory.backend.chapa;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Local record of a Chapa hosted-checkout transaction.
 *
 * <p>One row per initialization, keyed by a server-generated, unpredictable
 * {@link #txRef} that is unique in the database. The row is created
 * {@code PENDING} <em>before</em> Chapa is called and can only become
 * {@code COMPLETED} after server-side verification against Chapa's official
 * verification API matches reference, amount, currency and status. Pending,
 * failed, cancelled, expired and unknown transactions never touch the payment
 * ledger, sale balances or accounting.
 *
 * <p>No secret keys, card data or sensitive payment credentials are stored.
 * {@link #failureReason} is sanitized.
 *
 * <p>Tenant ownership: {@link #tenantId} is a plain column, and every service
 * path checks it before acting (see {@code ChapaPaymentService} /
 * {@code ChapaRefundService}). It deliberately does not use
 * {@code @TenantId}: the public webhook has no JWT tenant, and settlement
 * resolves the owner from the server-generated {@code tx_ref} first. The
 * explicit checks are the isolation boundary and are covered by
 * {@code ChapaSecurityIntegrationTest}.
 */
@Entity
@Table(name = "chapa_transactions",
        indexes = {
                @Index(name = "idx_chapa_tx_sale_order", columnList = "sale_order_id"),
                @Index(name = "idx_chapa_tx_customer", columnList = "customer_id"),
                @Index(name = "idx_chapa_tx_status", columnList = "status"),
                @Index(name = "idx_chapa_tx_tenant", columnList = "tenant_id"),
                @Index(name = "idx_chapa_tx_sale_status", columnList = "sale_order_id, status")
        })
@Getter
@Setter
@NoArgsConstructor
public class ChapaTransaction {

    /** Controlled internal state machine. */
    public enum Status {
        PENDING, COMPLETED, FAILED, CANCELLED, EXPIRED, UNKNOWN
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Server-generated unique, unpredictable Chapa transaction reference. */
    @Column(name = "tx_ref", nullable = false, unique = true, length = 64)
    private String txRef;

    /** Chapa-side reference once known (e.g. APxxxx), from verification/webhook. */
    @Column(name = "chapa_reference", length = 120)
    private String chapaReference;

    /** Provider name; always CHAPA for this integration. */
    @Column(name = "provider", nullable = false, length = 32)
    private String provider = "CHAPA";

    @Column(name = "status", nullable = false, length = 16)
    @Enumerated(EnumType.STRING)
    private Status status = Status.PENDING;

    @Column(name = "sale_order_id", nullable = false)
    private Long saleOrderId;

    /** Sale order number snapshot at initialization. */
    @Column(name = "sale_order_number", length = 64)
    private String saleOrderNumber;

    @Column(name = "customer_id")
    private Long customerId;

    /** Tenant/organization that owns this transaction. Checked by every service path. */
    @Column(name = "tenant_id", nullable = false, updatable = false, length = 100)
    private String tenantId = "default";

    /** Branch (warehouse name) the sale belongs to, when known. */
    @Column(name = "branch", length = 120)
    private String branch;

    @Column(name = "amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency = "ETB";

    /** Persisted hosted checkout URL returned by Chapa. */
    @Column(name = "checkout_url", length = 2048)
    private String checkoutUrl;

    /** CHAPA_MODE at initialization: sandbox or live. */
    @Column(name = "mode", nullable = false, length = 16)
    private String mode = "sandbox";

    /** sandbox test mode / live mode as reported by Chapa, when verified. */
    @Column(name = "chapa_mode", length = 16)
    private String chapaMode;

    @Column(name = "initialized_at")
    private LocalDateTime initializedAt;

    @Column(name = "initialization_failed_at")
    private LocalDateTime initializationFailedAt;

    /** Last verification attempt timestamp. */
    @Column(name = "verified_at")
    private LocalDateTime verifiedAt;

    @Column(name = "last_verification_attempt_at")
    private LocalDateTime lastVerificationAttemptAt;

    @Column(name = "verification_attempts", nullable = false)
    private int verificationAttempts = 0;

    /** Sanitized failure/verification error; never secrets or card data. */
    @Column(name = "failure_reason", length = 500)
    private String failureReason;

    /** Internal Payment.id created on settlement; exactly-once guard. */
    @Column(name = "payment_id", unique = true)
    private Long paymentId;

    /** Caller that created the initialization ("system" for webhooks). */
    @Column(name = "actor", length = 120)
    private String actor;

    /** Settlement actor: authenticated username or system process. */
    @Column(name = "settled_by", length = 120)
    private String settledBy;

    @Column(name = "settled_at")
    private LocalDateTime settledAt;

    // ---- Webhook bookkeeping (idempotent processing) ----

    /** Last webhook event identifier seen for this transaction. */
    @Column(name = "webhook_event_id", length = 200)
    private String webhookEventId;

    /** NOT_RECEIVED / RECEIVED / PROCESSED / DUPLICATE / REJECTED / ERROR. */
    @Column(name = "webhook_status", length = 32)
    private String webhookStatus;

    @Column(name = "webhook_received_at")
    private LocalDateTime webhookReceivedAt;

    @Column(name = "webhook_processed_at")
    private LocalDateTime webhookProcessedAt;

    @Column(name = "idempotency_key", length = 200)
    private String idempotencyKey;

    /** Amount snapshot of the original request, for idempotent match checks. */
    @Column(name = "init_amount_snapshot", precision = 15, scale = 2)
    private java.math.BigDecimal initAmountSnapshot;

    /** Provider outcome unknown (e.g. network timeout during initialization). */
    @Column(name = "initialization_ambiguous", nullable = false)
    private boolean initializationAmbiguous = false;

    /** Provider re-checked after ambiguous initialization timestamp. */
    @Column(name = "provider_init_checked_at")
    private LocalDateTime providerInitCheckedAt;

    /** Pending reservation expires at; expired pending can be reclaimed. */
    @Column(name = "reservation_expires_at")
    private LocalDateTime reservationExpiresAt;

    /** True when payment was verified after reservation expiry and stock was unavailable. */
    @Column(name = "reconciliation_required", nullable = false)
    private boolean reconciliationRequired = false;

    /** Reason / guidance for manual resolution or refund when reconciliation_required=true. */
    @Column(name = "reconciliation_note", length = 500)
    private String reconciliationNote;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version = 0L;
}
