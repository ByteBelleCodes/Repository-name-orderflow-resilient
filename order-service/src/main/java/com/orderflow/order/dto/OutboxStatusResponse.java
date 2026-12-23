package com.orderflow.order.dto;

import com.orderflow.order.domain.OutboxEvent;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OutboxStatusResponse(
        long totalEvents,
        long pendingCount,
        long publishedCount,
        long failedCount,
        List<OutboxEventItem> recentEvents
) {
    public record OutboxEventItem(
            UUID id,
            UUID aggregateId,
            String eventType,
            String status,
            int retryCount,
            String lastError,
            String correlationId,
            Instant createdAt,
            Instant publishedAt
    ) {
        public static OutboxEventItem from(OutboxEvent event) {
            return new OutboxEventItem(
                    event.getId(),
                    event.getAggregateId(),
                    event.getEventType(),
                    event.getStatus(),
                    event.getRetryCount(),
                    event.getLastError(),
                    event.getCorrelationId(),
                    event.getCreatedAt(),
                    event.getPublishedAt()
            );
        }
    }
}
