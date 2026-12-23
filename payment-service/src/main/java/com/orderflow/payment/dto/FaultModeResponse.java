package com.orderflow.payment.dto;

import com.orderflow.payment.domain.FaultMode;
import java.time.Instant;

public record FaultModeResponse(
        FaultMode mode,
        int delayMs,
        String description,
        Instant updatedAt
) {
}
