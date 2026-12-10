-- Transactional outbox: events are written with the change they describe and sent to
-- RabbitMQ by OutboxRelay after commit.
CREATE TABLE IF NOT EXISTS outbox_events (
    id           UUID          PRIMARY KEY,
    exchange     VARCHAR(255)  NOT NULL,
    routing_key  VARCHAR(255)  NOT NULL,
    event_type   VARCHAR(100)  NOT NULL,
    payload      JSONB         NOT NULL,
    created_at   TIMESTAMP(6)  NOT NULL,
    published_at TIMESTAMP(6),
    attempts     INT           NOT NULL DEFAULT 0,
    last_error   VARCHAR(1000)
);

-- The relay only ever scans unsent rows.
CREATE INDEX IF NOT EXISTS ix_outbox_events_unpublished
    ON outbox_events (created_at) WHERE published_at IS NULL;

-- Idempotent consumers: one row per event a consumer has already handled.
CREATE TABLE IF NOT EXISTS processed_events (
    consumer     VARCHAR(100)  NOT NULL,
    event_id     UUID          NOT NULL,
    processed_at TIMESTAMP(6)  NOT NULL,
    PRIMARY KEY (consumer, event_id)
);

CREATE INDEX IF NOT EXISTS ix_processed_events_processed_at ON processed_events (processed_at);
