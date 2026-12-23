package com.orderflow.order.dto;

public record DashboardMetricsResponse(
        long totalOrders,
        long pendingCount,
        long confirmedCount,
        long failedCount,
        long cancelledCount,
        long outboxPendingCount,
        long idempotentDuplicatesBlocked,
        long rateLimitedRequests
) {
}
