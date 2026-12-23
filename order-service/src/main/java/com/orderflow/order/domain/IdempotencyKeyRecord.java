package com.orderflow.order.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "idempotency_keys")
public class IdempotencyKeyRecord {

    @Id
    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;

    @Column(name = "order_id", nullable = false)
    private UUID orderId;

    @Column(name = "response_body", nullable = false, columnDefinition = "TEXT")
    private String responseBody;

    @Column(name = "http_status", nullable = false)
    private int httpStatus;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    public IdempotencyKeyRecord() {
    }

    public IdempotencyKeyRecord(String idempotencyKey, UUID orderId, String responseBody,
                                int httpStatus, Instant expiresAt) {
        this.idempotencyKey = idempotencyKey;
        this.orderId = orderId;
        this.responseBody = responseBody;
        this.httpStatus = httpStatus;
        this.createdAt = Instant.now();
        this.expiresAt = expiresAt;
    }

    public String getIdempotencyKey() { return idempotencyKey; }
    public UUID getOrderId() { return orderId; }
    public String getResponseBody() { return responseBody; }
    public int getHttpStatus() { return httpStatus; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getExpiresAt() { return expiresAt; }
}
