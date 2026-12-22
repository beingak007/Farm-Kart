# FARMKART — PostgreSQL Setup

> Phase 5 — 2026-12-22. PostgreSQL 16 hosts: `farmkart_framework` (metadata/grid
> engine) and `farmkart_warehouse_app` (warehouse photos/ratings/comments + live geo).

## Local development

```bash
docker compose up -d postgres
# user: farmkart / farmkart — DEV ONLY credentials
```

The compose service creates `farmkart_framework` as the default database and runs
`infra/postgres/init-warehouse-app-db.sql` to create `farmkart_warehouse_app`.
Both migrate themselves via programmatic Flyway beans at farm-kart-app startup
(`FrameworkDataSourceConfig`, `WarehouseAppDataSourceConfig`).

Connection env vars:

| Datasource | URL var | User/pass vars |
|---|---|---|
| framework | `POSTGRES_DATASOURCE_URL` | `POSTGRES_DATASOURCE_USERNAME` / `POSTGRES_DATASOURCE_PASSWORD` |
| warehouse-app | `WAREHOUSE_APP_DB_URL` | `WAREHOUSE_APP_DB_USER` / `WAREHOUSE_APP_DB_PASS` |

## Server configuration expectations

- PostgreSQL **16+**, UTF-8, server timezone UTC.
- Unlike MySQL, databases are **not** auto-created by the JDBC URL — environments must
  pre-create both databases (compose does this locally via the init script).

## Users and grants (beyond dev)

```sql
CREATE ROLE framework_app LOGIN PASSWORD '<secret>';
CREATE DATABASE farmkart_framework OWNER framework_app;
-- same pattern for warehouse_app
```

Owner-level rights are required while Flyway runs in-process at startup; when
migrations become a deploy job (Phase 11), the runtime role drops to
`SELECT/INSERT/UPDATE/DELETE` on the schema.

## PostgreSQL-specific notes for these databases

- warehouse-app uses `DOUBLE PRECISION` for live-location coordinates (engine-pinned,
  recorded in `DATABASE_COMPATIBILITY.md` §3).
- If an index on a large table is ever needed, use `CREATE INDEX CONCURRENTLY` **as
  the only statement in its migration file** (it cannot run inside a transaction).
- Transactional DDL means a failed PG migration rolls back cleanly — one more reason
  the shared defaults keep `validateOnMigrate=true` and fail fast.

## Backups

`pg_dump -Fc` nightly per database until managed HA lands (Phase 11); same
restore-rehearsal rule as MySQL.
