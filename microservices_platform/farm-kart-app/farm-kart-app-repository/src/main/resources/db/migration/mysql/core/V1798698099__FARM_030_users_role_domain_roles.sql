-- FARM_030 (recreated): widen users.role to the domain roles.
-- The original V1798094234 file was applied to a dev DB but never committed;
-- this replays it idempotently under a fresh version. The guard handles both
-- states: fresh DBs still carry the FARM-002 constraint (BUYER/VENDOR/ADMIN),
-- already-patched DBs carry the full list — either way it is rebuilt the same.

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
        'MASTER_ADMIN', 'ADMIN', 'VENDOR', 'DISTRIBUTOR', 'RESELLER',
        'BUYER', 'SELLER', 'CUSTOMER',
        'FARMER', 'YARD_OWNER', 'WAREHOUSE_OWNER'));
