-- FARM-033: business read/write data moves to Postgres (farmkart_app); see
-- db/migration/postgresql/V1799000000__FARM_033_business_schema.sql.
-- MySQL keeps configuration, application and login data only: users,
-- refresh_tokens, notifications, sheet_uploads, audit_logs,
-- processed_domain_events, event_outbox.

SET FOREIGN_KEY_CHECKS = 0;

DROP TABLE IF EXISTS
    vendors,
    categories,
    products,
    orders,
    order_items,
    payments,
    payouts,
    farmers,
    farmer_yard_requests,
    buyers,
    shipments,
    warehouses,
    warehouse_bookings,
    states,
    districts,
    mandi_markets,
    commodities,
    mandi_prices,
    mandi_ingestion_runs,
    yard_prices,
    crops,
    crop_categories,
    report_jobs,
    advisory_logs;

SET FOREIGN_KEY_CHECKS = 1;
