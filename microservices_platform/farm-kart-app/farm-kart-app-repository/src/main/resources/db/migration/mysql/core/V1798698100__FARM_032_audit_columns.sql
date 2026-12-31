-- FARM_032: Yagna-style audit columns on every entity table.
-- Who created/changed each row (ids + names), when (epoch millis), plus
-- soft-delete and expiry markers. Filled by FkAuditEntity on persist/update;
-- rows written by system jobs keep NULL user columns. Dates for rows that
-- existed before this migration stay NULL (audit starts now, nothing is faked).

ALTER TABLE users
    ADD COLUMN created_user_id BIGINT NULL,
    ADD COLUMN updated_user_id BIGINT NULL,
    ADD COLUMN created_date BIGINT NULL,
    ADD COLUMN updated_date BIGINT NULL,
    ADD COLUMN expired_date BIGINT NULL,
    ADD COLUMN is_deleted TINYINT(1) NOT NULL DEFAULT 0,
    ADD COLUMN created_user_name VARCHAR(255) NULL,
    ADD COLUMN updated_user_name VARCHAR(255) NULL,
    ADD COLUMN user_display_name VARCHAR(255) NULL;

ALTER TABLE vendors
    ADD COLUMN created_user_id BIGINT NULL,
    ADD COLUMN updated_user_id BIGINT NULL,
    ADD COLUMN created_date BIGINT NULL,
    ADD COLUMN updated_date BIGINT NULL,
    ADD COLUMN expired_date BIGINT NULL,
    ADD COLUMN is_deleted TINYINT(1) NOT NULL DEFAULT 0,
    ADD COLUMN created_user_name VARCHAR(255) NULL,
    ADD COLUMN updated_user_name VARCHAR(255) NULL,
    ADD COLUMN user_display_name VARCHAR(255) NULL;

ALTER TABLE products
    ADD COLUMN created_user_id BIGINT NULL,
    ADD COLUMN updated_user_id BIGINT NULL,
    ADD COLUMN created_date BIGINT NULL,
    ADD COLUMN updated_date BIGINT NULL,
    ADD COLUMN expired_date BIGINT NULL,
    ADD COLUMN is_deleted TINYINT(1) NOT NULL DEFAULT 0,
    ADD COLUMN created_user_name VARCHAR(255) NULL,
    ADD COLUMN updated_user_name VARCHAR(255) NULL,
    ADD COLUMN user_display_name VARCHAR(255) NULL;

ALTER TABLE orders
    ADD COLUMN created_user_id BIGINT NULL,
    ADD COLUMN updated_user_id BIGINT NULL,
    ADD COLUMN created_date BIGINT NULL,
    ADD COLUMN updated_date BIGINT NULL,
    ADD COLUMN expired_date BIGINT NULL,
    ADD COLUMN is_deleted TINYINT(1) NOT NULL DEFAULT 0,
    ADD COLUMN created_user_name VARCHAR(255) NULL,
    ADD COLUMN updated_user_name VARCHAR(255) NULL,
    ADD COLUMN user_display_name VARCHAR(255) NULL;

ALTER TABLE order_items
    ADD COLUMN created_user_id BIGINT NULL,
    ADD COLUMN updated_user_id BIGINT NULL,
    ADD COLUMN created_date BIGINT NULL,
    ADD COLUMN updated_date BIGINT NULL,
    ADD COLUMN expired_date BIGINT NULL,
    ADD COLUMN is_deleted TINYINT(1) NOT NULL DEFAULT 0,
    ADD COLUMN created_user_name VARCHAR(255) NULL,
    ADD COLUMN updated_user_name VARCHAR(255) NULL,
    ADD COLUMN user_display_name VARCHAR(255) NULL;

ALTER TABLE payments
    ADD COLUMN created_user_id BIGINT NULL,
    ADD COLUMN updated_user_id BIGINT NULL,
    ADD COLUMN created_date BIGINT NULL,
    ADD COLUMN updated_date BIGINT NULL,
    ADD COLUMN expired_date BIGINT NULL,
    ADD COLUMN is_deleted TINYINT(1) NOT NULL DEFAULT 0,
    ADD COLUMN created_user_name VARCHAR(255) NULL,
    ADD COLUMN updated_user_name VARCHAR(255) NULL,
    ADD COLUMN user_display_name VARCHAR(255) NULL;

ALTER TABLE notifications
    ADD COLUMN created_user_id BIGINT NULL,
    ADD COLUMN updated_user_id BIGINT NULL,
    ADD COLUMN created_date BIGINT NULL,
    ADD COLUMN updated_date BIGINT NULL,
    ADD COLUMN expired_date BIGINT NULL,
    ADD COLUMN is_deleted TINYINT(1) NOT NULL DEFAULT 0,
    ADD COLUMN created_user_name VARCHAR(255) NULL,
    ADD COLUMN updated_user_name VARCHAR(255) NULL,
    ADD COLUMN user_display_name VARCHAR(255) NULL;

ALTER TABLE refresh_tokens
    ADD COLUMN created_user_id BIGINT NULL,
    ADD COLUMN updated_user_id BIGINT NULL,
    ADD COLUMN created_date BIGINT NULL,
    ADD COLUMN updated_date BIGINT NULL,
    ADD COLUMN expired_date BIGINT NULL,
    ADD COLUMN is_deleted TINYINT(1) NOT NULL DEFAULT 0,
    ADD COLUMN created_user_name VARCHAR(255) NULL,
    ADD COLUMN updated_user_name VARCHAR(255) NULL,
    ADD COLUMN user_display_name VARCHAR(255) NULL;

ALTER TABLE sheet_uploads
    ADD COLUMN created_user_id BIGINT NULL,
    ADD COLUMN updated_user_id BIGINT NULL,
    ADD COLUMN created_date BIGINT NULL,
    ADD COLUMN updated_date BIGINT NULL,
    ADD COLUMN expired_date BIGINT NULL,
    ADD COLUMN is_deleted TINYINT(1) NOT NULL DEFAULT 0,
    ADD COLUMN created_user_name VARCHAR(255) NULL,
    ADD COLUMN updated_user_name VARCHAR(255) NULL,
    ADD COLUMN user_display_name VARCHAR(255) NULL;
