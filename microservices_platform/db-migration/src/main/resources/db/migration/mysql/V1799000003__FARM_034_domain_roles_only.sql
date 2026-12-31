-- FARM-034: only the real domain roles remain — MASTER_ADMIN, FARMER,
-- YARD_OWNER, WAREHOUSE_OWNER, BUYER. Legacy alias accounts move to their
-- domain role: the farm side (VENDOR/SELLER/RESELLER) to FARMER, the yard
-- side (DISTRIBUTOR) to YARD_OWNER, shoppers (CUSTOMER) to BUYER and ADMIN
-- to MASTER_ADMIN. Same guarded constraint rebuild pattern as FARM_030.

UPDATE users SET role = 'FARMER'       WHERE role IN ('VENDOR', 'SELLER', 'RESELLER');
UPDATE users SET role = 'YARD_OWNER'   WHERE role = 'DISTRIBUTOR';
UPDATE users SET role = 'BUYER'        WHERE role = 'CUSTOMER';
UPDATE users SET role = 'MASTER_ADMIN' WHERE role = 'ADMIN';

SET @has_chk := (SELECT COUNT(*) FROM information_schema.TABLE_CONSTRAINTS
    WHERE CONSTRAINT_SCHEMA = DATABASE()
      AND TABLE_NAME = 'users'
      AND CONSTRAINT_NAME = 'chk_users_role');

SET @ddl := IF(@has_chk > 0, 'ALTER TABLE users DROP CHECK chk_users_role', 'SELECT 1');
PREPARE drop_chk FROM @ddl;
EXECUTE drop_chk;
DEALLOCATE PREPARE drop_chk;

ALTER TABLE users
    ADD CONSTRAINT chk_users_role CHECK (role IN (
        'MASTER_ADMIN', 'FARMER', 'YARD_OWNER', 'WAREHOUSE_OWNER', 'BUYER'));
