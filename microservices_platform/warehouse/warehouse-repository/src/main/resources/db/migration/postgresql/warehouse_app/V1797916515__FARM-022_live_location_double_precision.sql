-- Entities map latitude/longitude as Double (float8); the original migration
-- created DECIMAL columns, which fails Hibernate schema validation.
ALTER TABLE warehouse_booking_live
    ALTER COLUMN latitude  TYPE DOUBLE PRECISION,
    ALTER COLUMN longitude TYPE DOUBLE PRECISION;

ALTER TABLE warehouse_booking_locations
    ALTER COLUMN latitude  TYPE DOUBLE PRECISION,
    ALTER COLUMN longitude TYPE DOUBLE PRECISION;
