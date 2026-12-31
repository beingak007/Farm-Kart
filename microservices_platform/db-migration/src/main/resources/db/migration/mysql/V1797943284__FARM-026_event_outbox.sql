-- FARM-026: transactional outbox for domain events (Phase 6).
-- Events are written here in the same transaction as the business change;
-- the OutboxRelay in starter-common polls unpublished rows and delivers them
-- to Kafka (at-least-once), then marks them published. Published rows are
-- purged after seven days.
CREATE TABLE IF NOT EXISTS event_outbox (
    id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    topic           VARCHAR(200)    NOT NULL,
    partition_key   VARCHAR(100)    NULL,
    payload_type    VARCHAR(255)    NOT NULL,
    payload         JSON            NOT NULL,
    correlation_id  VARCHAR(64)     NULL,
    attempts        INT             NOT NULL DEFAULT 0,
    last_error      VARCHAR(500)    NULL,
    created_at      DATETIME(6)     NOT NULL,
    published_at    DATETIME(6)     NULL,
    PRIMARY KEY (id),
    KEY idx_event_outbox_pending (published_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
