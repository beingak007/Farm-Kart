-- FARM-028: farmer → yard delivery requests.
-- A farmer offers produce to a yard at an expected price; the yard accepts or
-- rejects; only an ACCEPTED request may be COMPLETED (material delivered).
CREATE TABLE farmer_yard_requests (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    farmer_id       BIGINT         NOT NULL,
    material_name   VARCHAR(255)   NOT NULL,
    quantity        DECIMAL(12, 3) NOT NULL,
    unit            VARCHAR(30)    NOT NULL,
    expected_price  DECIMAL(12, 2) NOT NULL,
    yard_name       VARCHAR(255)   NOT NULL,
    note            VARCHAR(500)   NULL,
    status          VARCHAR(20)    NOT NULL DEFAULT 'PENDING',
    decision_note   VARCHAR(500)   NULL,
    requested_at    TIMESTAMP(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    decided_at      TIMESTAMP(6)   NULL,
    completed_at    TIMESTAMP(6)   NULL,
    updated_at      TIMESTAMP(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_yard_request_farmer FOREIGN KEY (farmer_id) REFERENCES farmers (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE INDEX idx_yard_requests_farmer ON farmer_yard_requests (farmer_id);
CREATE INDEX idx_yard_requests_status ON farmer_yard_requests (status);
