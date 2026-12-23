package com.orderflow.order.dto;

import java.time.Instant;

public record ErrorResponse(
        int status,
        String error,
        String message,
        String correlationId,
        Instant timestamp
) {
}
