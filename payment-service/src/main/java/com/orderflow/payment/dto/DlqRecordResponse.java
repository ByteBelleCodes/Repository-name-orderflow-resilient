package com.orderflow.payment.dto;

import com.orderflow.payment.domain.DlqAuditRecord;
import com.orderflow.payment.domain.DlqStatus;

import java.time.Instant;
import java.util.UUID;

public record DlqRecordResponse(
        UUID id,
        UUID eventId,
        UUID orderId,
        String correlationId,
        String payload,
        String errorType,
        String errorMessage,
        DlqStatus status,
        int replayCount,
        Instant failedAt,
        Instant replayedAt
) {
    public static DlqRecordResponse from(DlqAuditRecord record) {
        return new DlqRecordResponse(
                record.getId(),
                record.getEventId(),
                record.getOrderId(),
                record.getCorrelationId(),
                record.getPayload(),
                record.getErrorType(),
                record.getErrorMessage(),
                record.getStatus(),
                record.getReplayCount(),
                record.getFailedAt(),
                record.getReplayedAt()
        );
    }
}
