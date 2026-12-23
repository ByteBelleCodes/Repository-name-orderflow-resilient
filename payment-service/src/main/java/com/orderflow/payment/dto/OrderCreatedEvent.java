package com.orderflow.payment.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OrderCreatedEvent(
        UUID eventId,
        UUID orderId,
        String customerId,
        String productSku,
        Integer quantity,
        BigDecimal amount,
        String currency,
        String correlationId,
        Instant occurredAt
) {
}
