package com.inventory.backend.chapa;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * Record of a received Chapa webhook event for database-backed duplicate
 * detection and processing audit. {@code eventKey} is unique; re-deliveries
 * are acknowledged without reprocessing. Only a sanitized payload summary is
 * stored - never secrets, card data, or full customer PII.
 */
@Entity
@Table(name = "chapa_webhook_events")
@Getter
@Setter
@NoArgsConstructor
public class ChapaWebhookEvent {

    public enum ProcessingStatus { RECEIVED, PROCESSED, DUPLICATE, REJECTED, ERROR }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_key", nullable = false, unique = true, length = 128)
    private String eventKey;

    @Column(name = "event_type", length = 100)
    private String eventType;

    @Column(name = "tx_ref", length = 64)
    private String txRef;

    @Column(name = "processing_status", nullable = false, length = 32)
    @Enumerated(EnumType.STRING)
    private ProcessingStatus processingStatus = ProcessingStatus.RECEIVED;

    @Column(name = "error", length = 500)
    private String error;

    @Column(name = "payload_summary", length = 2000)
    private String payloadSummary;

    @CreationTimestamp
    @Column(name = "received_at", nullable = false, updatable = false)
    private LocalDateTime receivedAt;

    @Column(name = "processed_at")
    private LocalDateTime processedAt;
}
