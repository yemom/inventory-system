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
 * One Chapa gateway refund attempt for a verified, completed Chapa payment.
 * Outgoing money only; the original payment row is never modified.
 *
 * <p>Tenant ownership uses a plain {@link #tenantId} column checked explicitly
 * by {@code ChapaRefundService} (same rationale as {@link ChapaTransaction}:
 * provider callbacks have no JWT tenant).
 */
@Entity
@Table(name = "chapa_refunds")
@Getter
@Setter
@NoArgsConstructor
public class ChapaRefund {

    public enum Status { REQUESTED, INITIATED, COMPLETED, FAILED, REVERSED, AMBIGUOUS }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "chapa_transaction_id", nullable = false)
    private Long chapaTransactionId;

    @Column(name = "tx_ref", nullable = false, length = 64)
    private String txRef;

    @Column(name = "payment_id", nullable = false)
    private Long paymentId;

    @Column(name = "sale_order_id", nullable = false)
    private Long saleOrderId;

    @Column(name = "customer_id")
    private Long customerId;

    /** Tenant/organization that owns this refund. Checked by every service path. */
    @Column(name = "tenant_id", nullable = false, updatable = false, length = 100)
    private String tenantId = "default";

    @Column(name = "branch", length = 120)
    private String branch;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency = "ETB";

    @Column(length = 500)
    private String reason;

    @Column(nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    private Status status = Status.REQUESTED;

    @Column(name = "idempotency_key", nullable = false, length = 200)
    private String idempotencyKey;

    @Column(name = "chapa_refund_id", length = 200)
    private String chapaRefundId;

    @Column(name = "original_chapa_reference", length = 200)
    private String originalChapaReference;

    @Column(name = "refund_payment_id")
    private Long refundPaymentId;

    @Column(name = "initiated_at")
    private LocalDateTime initiatedAt;

    @Column(name = "verification_attempts", nullable = false)
    private int verificationAttempts = 0;

    @Column(name = "verified_at")
    private LocalDateTime verifiedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Column(name = "failure_reason", length = 500)
    private String failureReason;

    @Column(length = 120)
    private String actor;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Version
    @Column(nullable = false)
    private Long version = 0L;
}
