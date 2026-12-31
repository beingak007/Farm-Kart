-- FARM-031: normalized, India-wide mandi price schema fed from Government of
-- India open data (AGMARKNET via data.gov.in, resource 9ef84268-d588-465a-a308-a864a43d0070).
--
-- Reference tables (states -> districts -> mandi_markets, plus commodities)
-- grow from the ingested feed itself. mandi_prices becomes a fact table keyed
-- by (market, commodity, variety, grade, arrival_date): one row per market,
-- per commodity variant, per day — re-syncs can never duplicate a day.
-- Prices are INR per quintal as reported by the source; a missing price is
-- NULL, never zero. Existing rows of the old denormalized table are migrated,
-- not dropped.

CREATE TABLE states (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    state_name VARCHAR(100) NOT NULL,
    state_code VARCHAR(10)  NULL,
    created_at DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_states_name UNIQUE (state_name)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE districts (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    state_id      BIGINT       NOT NULL,
    district_name VARCHAR(120) NOT NULL,
    district_code VARCHAR(10)  NULL,
    created_at    DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_districts_state FOREIGN KEY (state_id) REFERENCES states (id),
    CONSTRAINT uk_districts_state_name UNIQUE (state_id, district_name)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE mandi_markets (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    district_id BIGINT       NOT NULL,
    market_name VARCHAR(200) NOT NULL,
    market_code VARCHAR(20)  NULL,
    created_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_markets_district FOREIGN KEY (district_id) REFERENCES districts (id),
    CONSTRAINT uk_markets_district_name UNIQUE (district_id, market_name)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE commodities (
    id                 BIGINT AUTO_INCREMENT PRIMARY KEY,
    commodity_name     VARCHAR(150) NOT NULL,
    commodity_category VARCHAR(100) NULL,
    created_at         DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_commodities_name UNIQUE (commodity_name)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- Every sync (scheduled or manual) is logged here: what ran, when, how many
-- records were fetched/inserted/updated/skipped/rejected, and why it failed.
CREATE TABLE mandi_ingestion_runs (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    source           VARCHAR(80)   NOT NULL,
    trigger_type     VARCHAR(20)   NOT NULL,
    status           VARCHAR(20)   NOT NULL,
    started_at       DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    finished_at      DATETIME(6)   NULL,
    records_fetched  INT           NOT NULL DEFAULT 0,
    records_inserted INT           NOT NULL DEFAULT 0,
    records_updated  INT           NOT NULL DEFAULT 0,
    records_skipped  INT           NOT NULL DEFAULT 0,
    records_rejected INT           NOT NULL DEFAULT 0,
    error_message    VARCHAR(1000) NULL
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE INDEX idx_ingestion_runs_status ON mandi_ingestion_runs (status, finished_at);

-- ── Rebuild mandi_prices as a normalized fact table ─────────────────────────

RENAME TABLE mandi_prices TO mandi_prices_legacy;

CREATE TABLE mandi_prices (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    market_id    BIGINT         NOT NULL,
    commodity_id BIGINT         NOT NULL,
    variety      VARCHAR(100)   NOT NULL DEFAULT 'Other',
    grade        VARCHAR(50)    NOT NULL DEFAULT 'FAQ',
    arrival_date DATE           NOT NULL,
    min_price    DECIMAL(12, 2) NULL,
    max_price    DECIMAL(12, 2) NULL,
    modal_price  DECIMAL(12, 2) NOT NULL,
    source       VARCHAR(80)    NOT NULL DEFAULT 'AGMARKNET',
    created_at   DATETIME(6)    NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at   DATETIME(6)    NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_mandi_prices_market FOREIGN KEY (market_id) REFERENCES mandi_markets (id),
    CONSTRAINT fk_mandi_prices_commodity FOREIGN KEY (commodity_id) REFERENCES commodities (id),
    CONSTRAINT uk_mandi_prices_daily UNIQUE (market_id, commodity_id, variety, grade, arrival_date)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE INDEX idx_mandi_prices_commodity_date ON mandi_prices (commodity_id, arrival_date);
CREATE INDEX idx_mandi_prices_market_date ON mandi_prices (market_id, arrival_date);
CREATE INDEX idx_mandi_prices_date ON mandi_prices (arrival_date);

-- ── Migrate legacy rows (denormalized strings -> reference ids) ─────────────

INSERT INTO states (state_name)
SELECT DISTINCT TRIM(l.state)
FROM mandi_prices_legacy l
WHERE TRIM(l.state) <> '';

INSERT INTO districts (state_id, district_name)
SELECT DISTINCT s.id, TRIM(l.district)
FROM mandi_prices_legacy l
         JOIN states s ON s.state_name = TRIM(l.state)
WHERE TRIM(l.district) <> '';

INSERT INTO mandi_markets (district_id, market_name)
SELECT DISTINCT d.id, TRIM(l.mandi_name)
FROM mandi_prices_legacy l
         JOIN states s ON s.state_name = TRIM(l.state)
         JOIN districts d ON d.state_id = s.id AND d.district_name = TRIM(l.district)
WHERE TRIM(l.mandi_name) <> '';

INSERT INTO commodities (commodity_name)
SELECT DISTINCT TRIM(l.crop_name)
FROM mandi_prices_legacy l
WHERE TRIM(l.crop_name) <> '';

-- Legacy rows carried a single price_per_quintal: that was the modal price.
-- INSERT IGNORE: if two legacy rows collapse onto the same daily key, the
-- first (oldest) wins and the duplicate is dropped.
INSERT IGNORE INTO mandi_prices (market_id, commodity_id, variety, grade, arrival_date,
                                 min_price, max_price, modal_price, source, created_at)
SELECT m.id,
       c.id,
       'Other',
       'FAQ',
       l.price_date,
       l.min_price,
       l.max_price,
       l.price_per_quintal,
       l.source,
       l.created_at
FROM mandi_prices_legacy l
         JOIN states s ON s.state_name = TRIM(l.state)
         JOIN districts d ON d.state_id = s.id AND d.district_name = TRIM(l.district)
         JOIN mandi_markets m ON m.district_id = d.id AND m.market_name = TRIM(l.mandi_name)
         JOIN commodities c ON c.commodity_name = TRIM(l.crop_name);

DROP TABLE mandi_prices_legacy;
