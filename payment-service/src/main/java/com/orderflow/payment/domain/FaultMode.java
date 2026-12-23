package com.orderflow.payment.domain;

public enum FaultMode {
    NORMAL("Healthy processing with immediate payment settlement"),
    SLOW("Injects artificial latency to simulate degraded downstream gateway"),
    TRANSIENT_FAILURE("Throws retryable errors to trigger exponential backoff"),
    POISON_MESSAGE("Rejects messages immediately into the Dead-Letter Queue");

    private final String description;

    FaultMode(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
