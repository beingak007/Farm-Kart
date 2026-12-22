-- Entities map these as java.lang.Double; the original migrations created
-- DECIMAL columns, which fails Hibernate schema validation (expects DOUBLE).
ALTER TABLE farmers            MODIFY farm_area_acres         DOUBLE NULL;
ALTER TABLE shipments          MODIFY weight_kg               DOUBLE NULL;
ALTER TABLE warehouses
    MODIFY total_capacity_tons     DOUBLE NOT NULL,
    MODIFY available_capacity_tons DOUBLE NOT NULL,
    MODIFY latitude                DOUBLE NULL,
    MODIFY longitude               DOUBLE NULL;
ALTER TABLE warehouse_bookings
    MODIFY quantity_tons           DOUBLE NOT NULL,
    MODIFY distance_km             DOUBLE NULL,
    MODIFY pickup_latitude         DOUBLE NULL,
    MODIFY pickup_longitude        DOUBLE NULL;
