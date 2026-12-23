-- FARM-029: the yard price board.
-- Yards publish what they pay per material; farmers browse the active board.
-- Republishing deactivates the previous (yard, material) row — latest price
-- stays active, history is kept.
CREATE TABLE yard_prices (
    id                   BIGINT AUTO_INCREMENT PRIMARY KEY,
    yard_name            VARCHAR(255)   NOT NULL,
    material_name        VARCHAR(255)   NOT NULL,
    unit                 VARCHAR(30)    NOT NULL,
    price_per_unit       DECIMAL(12, 2) NOT NULL,
    note                 VARCHAR(500)   NULL,
    published_by_user_id BIGINT         NOT NULL,
    active               BOOLEAN        NOT NULL DEFAULT TRUE,
    published_at         TIMESTAMP(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at           TIMESTAMP(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE INDEX idx_yard_prices_material_active ON yard_prices (material_name, active);
CREATE INDEX idx_yard_prices_yard_active ON yard_prices (yard_name, active);
