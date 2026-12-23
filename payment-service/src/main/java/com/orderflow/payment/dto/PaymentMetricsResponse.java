package com.orderflow.payment.dto;

public record PaymentMetricsResponse(
        long totalProcessed,
        long succeededCount,
        long failedCount,
        long dlqCount,
        long dlqOpenCount,
        long replayedCount,
        long duplicateEventsIgnored
) {
}
