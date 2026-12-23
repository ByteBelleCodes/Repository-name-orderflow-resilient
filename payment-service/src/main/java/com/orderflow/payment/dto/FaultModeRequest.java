package com.orderflow.payment.dto;

import com.orderflow.payment.domain.FaultMode;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record FaultModeRequest(
        @NotNull(message = "mode is required")
        FaultMode mode,

        @Min(0)
        @Max(10000)
        Integer delayMs
) {
}
