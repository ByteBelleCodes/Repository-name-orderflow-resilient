package com.orderflow.payment.dto;

public record ReplayResponse(
        int replayedCount,
        String message
) {
}
