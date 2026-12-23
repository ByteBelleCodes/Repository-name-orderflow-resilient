package com.orderflow.order.dto;

import com.orderflow.order.domain.Order;
import com.orderflow.order.domain.OrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OrderResponse(
        UUID id,
        String customerId,
        String productSku,
        Integer quantity,
        BigDecimal amount,
        String currency,
        OrderStatus status,
        String failureReason,
        String correlationId,
        String idempotencyKey,
        Instant createdAt,
        Instant updatedAt,
        boolean idempotentReplay
) {
    public static OrderResponse from(Order order, boolean idempotentReplay) {
        return new OrderResponse(
                order.getId(),
                order.getCustomerId(),
                order.getProductSku(),
                order.getQuantity(),
                order.getAmount(),
                order.getCurrency(),
                order.getStatus(),
                order.getFailureReason(),
                order.getCorrelationId(),
                order.getIdempotencyKey(),
                order.getCreatedAt(),
                order.getUpdatedAt(),
                idempotentReplay
        );
    }

    public OrderResponse asReplay() {
        return new OrderResponse(
                id, customerId, productSku, quantity, amount, currency,
                status, failureReason, correlationId, idempotencyKey,
                createdAt, updatedAt, true
        );
    }
}
