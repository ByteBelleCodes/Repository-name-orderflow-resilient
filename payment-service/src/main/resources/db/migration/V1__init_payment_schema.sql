CREATE TABLE payments (
    id              UUID PRIMARY KEY,
    order_id        UUID            NOT NULL UNIQUE,
    customer_id     VARCHAR(100)    NOT NULL,
    amount          NUMERIC(12, 2)  NOT NULL CHECK (amount > 0),
    currency        VARCHAR(3)      NOT NULL DEFAULT 'USD',
    status          VARCHAR(32)     NOT NULL,
    failure_reason  TEXT,
    correlation_id  VARCHAR(128)    NOT NULL,
    processed_at    TIMESTAMPTZ     NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_payments_status ON payments (status);
CREATE INDEX idx_payments_processed_at ON payments (processed_at DESC);

CREATE TABLE processed_events (
    event_id        UUID PRIMARY KEY,
    event_type      VARCHAR(64)     NOT NULL,
    order_id        UUID            NOT NULL,
    correlation_id  VARCHAR(128)    NOT NULL,
    processed_at    TIMESTAMPTZ     NOT NULL DEFAULT NOW()
);

CREATE TABLE dlq_audit (
    id              UUID PRIMARY KEY,
    event_id        UUID            NOT NULL,
    order_id        UUID            NOT NULL,
    correlation_id  VARCHAR(128)    NOT NULL,
    payload         TEXT            NOT NULL,
    error_type      VARCHAR(64)     NOT NULL,
    error_message   TEXT            NOT NULL,
    status          VARCHAR(32)     NOT NULL DEFAULT 'OPEN',
    replay_count    INTEGER         NOT NULL DEFAULT 0,
    failed_at       TIMESTAMPTZ     NOT NULL DEFAULT NOW(),
    replayed_at     TIMESTAMPTZ
);

CREATE INDEX idx_dlq_audit_status ON dlq_audit (status);
CREATE INDEX idx_dlq_audit_failed_at ON dlq_audit (failed_at DESC);
