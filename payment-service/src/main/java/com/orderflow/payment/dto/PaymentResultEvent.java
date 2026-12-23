package com.orderflow.payment.dto;

import java.time.Instant;
import java.util.UUID;

public record PaymentResultEvent(
        UUID eventId,
        UUID orderId,
        UUID paymentId,
        String status,
        String failureReason,
        String correlationId,
        Instant occurredAt
) {
}
