package com.orderflow.payment.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "dlq_audit")
public class DlqAuditRecord {

    @Id
    private UUID id;

    @Column(name = "event_id", nullable = false)
    private UUID eventId;

    @Column(name = "order_id", nullable = false)
    private UUID orderId;

    @Column(name = "correlation_id", nullable = false, length = 128)
    private String correlationId;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String payload;

    @Column(name = "error_type", nullable = false, length = 64)
    private String errorType;

    @Column(name = "error_message", nullable = false, columnDefinition = "TEXT")
    private String errorMessage;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private DlqStatus status = DlqStatus.OPEN;

    @Column(name = "replay_count", nullable = false)
    private int replayCount = 0;

    @Column(name = "failed_at", nullable = false)
    private Instant failedAt;

    @Column(name = "replayed_at")
    private Instant replayedAt;

    public DlqAuditRecord() {
    }

    public DlqAuditRecord(UUID id, UUID eventId, UUID orderId, String correlationId,
                          String payload, String errorType, String errorMessage) {
        this.id = id;
        this.eventId = eventId;
        this.orderId = orderId;
        this.correlationId = correlationId;
        this.payload = payload;
        this.errorType = errorType;
        this.errorMessage = errorMessage;
        this.status = DlqStatus.OPEN;
        this.replayCount = 0;
        this.failedAt = Instant.now();
    }

    public void markReplayed() {
        this.status = DlqStatus.REPLAYED;
        this.replayCount++;
        this.replayedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getEventId() { return eventId; }
    public UUID getOrderId() { return orderId; }
    public String getCorrelationId() { return correlationId; }
    public String getPayload() { return payload; }
    public String getErrorType() { return errorType; }
    public String getErrorMessage() { return errorMessage; }
    public DlqStatus getStatus() { return status; }
    public int getReplayCount() { return replayCount; }
    public Instant getFailedAt() { return failedAt; }
    public Instant getReplayedAt() { return replayedAt; }
}
