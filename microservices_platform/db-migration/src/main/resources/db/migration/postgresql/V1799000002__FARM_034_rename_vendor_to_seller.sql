-- FARM-034: "vendor" is not a FarmCart word — the marketplace seller profile
-- is called a seller everywhere (entity Seller, /api/v1/sellers, SELLER role
-- alias). Renames the business tables/columns to match the JPA entities.

ALTER TABLE vendors RENAME TO sellers;

ALTER TABLE products RENAME COLUMN vendor_id TO seller_id;
ALTER TABLE orders RENAME COLUMN vendor_id TO seller_id;
ALTER TABLE payouts RENAME COLUMN vendor_id TO seller_id;

ALTER INDEX idx_vendors_user_id RENAME TO idx_sellers_user_id;
ALTER INDEX idx_products_vendor_id RENAME TO idx_products_seller_id;
