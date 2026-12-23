CREATE TABLE orders (
    id              UUID PRIMARY KEY,
    customer_id     VARCHAR(100)    NOT NULL,
    product_sku     VARCHAR(100)    NOT NULL,
    quantity        INTEGER         NOT NULL CHECK (quantity > 0),
    amount          NUMERIC(12, 2)  NOT NULL CHECK (amount > 0),
    currency        VARCHAR(3)      NOT NULL DEFAULT 'USD',
    status          VARCHAR(32)     NOT NULL,
    failure_reason  TEXT,
    correlation_id  VARCHAR(128)    NOT NULL,
    idempotency_key VARCHAR(128)    NOT NULL UNIQUE,
    created_at      TIMESTAMPTZ     NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ     NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_orders_status ON orders (status);
CREATE INDEX idx_orders_created_at ON orders (created_at DESC);
CREATE INDEX idx_orders_correlation_id ON orders (correlation_id);

CREATE TABLE outbox_events (
    id              UUID PRIMARY KEY,
    aggregate_type  VARCHAR(64)     NOT NULL,
    aggregate_id    UUID            NOT NULL,
    event_type      VARCHAR(64)     NOT NULL,
    payload         TEXT            NOT NULL,
    correlation_id  VARCHAR(128)    NOT NULL,
    status          VARCHAR(32)     NOT NULL DEFAULT 'PENDING',
    retry_count     INTEGER         NOT NULL DEFAULT 0,
    last_error      TEXT,
    created_at      TIMESTAMPTZ     NOT NULL DEFAULT NOW(),
    published_at    TIMESTAMPTZ
);

CREATE INDEX idx_outbox_status_created ON outbox_events (status, created_at ASC);

CREATE TABLE idempotency_keys (
    idempotency_key VARCHAR(128)    PRIMARY KEY,
    order_id        UUID            NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    response_body   TEXT            NOT NULL,
    http_status     INTEGER         NOT NULL,
    created_at      TIMESTAMPTZ     NOT NULL DEFAULT NOW(),
    expires_at      TIMESTAMPTZ     NOT NULL
);

CREATE INDEX idx_idempotency_expires_at ON idempotency_keys (expires_at);
