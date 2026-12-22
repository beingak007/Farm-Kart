# FARMKART — MySQL Setup

> Phase 5 — 2026-12-22. MySQL 8 hosts: `farmkart` (shared commerce DB, per-context
> Flyway histories), `farmkart_notification`, `farmkart_agent`.

## Local development

The root `docker-compose.yml` starts MySQL 8 with the app user and `farmkart` DB:

```bash
docker compose up -d mysql
# user: farmkart / farmkart, root: root — DEV ONLY credentials
```

The services create their own databases on first connection
(`createDatabaseIfNotExist=true` in the JDBC URLs) and migrate themselves via Flyway
on startup — no manual schema steps, fresh or upgrade (see
`DATABASE_ARCHITECTURE.md` §2).

Connection env vars (defaults in each `application.yml`):

| Service | URL var | User/pass vars |
|---|---|---|
| farm-kart-app | `MYSQL_DATASOURCE_URL` | `MYSQL_DATASOURCE_USERNAME` / `MYSQL_DATASOURCE_PASSWORD` |
| notification | `NOTIF_DB_URL` | `NOTIF_DB_USER` / `NOTIF_DB_PASS` |
| agent | `AGENT_DB_URL` | `AGENT_DB_USER` / `AGENT_DB_PASS` |

## Server configuration expectations

- MySQL **8.0+**, InnoDB, `utf8mb4` default charset.
- Server timezone UTC (`default-time-zone = '+00:00'`); JDBC URLs may add
  `serverTimezone=UTC`.
- `lower_case_table_names` consistent across environments (identifiers are lowercase
  snake_case, so either setting works — just don't vary it).
- Dev convenience flags (`allowPublicKeyRetrieval=true`, `useSSL=false`) are **dev
  only**; production uses TLS and no public key retrieval.

## Users and grants (beyond dev)

One application user per database, least privilege:

```sql
CREATE USER 'farmkart_app'@'%' IDENTIFIED BY '<secret>';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, DROP, REFERENCES
    ON farmkart.* TO 'farmkart_app'@'%';
-- same pattern: farmkart_notification → notification user, farmkart_agent → agent user
```

DDL rights are required because Flyway runs in-process at startup. When migrations
move to a deploy-time job (Phase 11), the runtime user drops to DML-only and the job
user keeps DDL.

`createDatabaseIfNotExist=true` additionally needs `CREATE` on `*.*` — acceptable in
dev; in managed environments pre-create the databases and drop that URL flag.

## Flyway history tables in `farmkart`

`flyway_schema_history_{core,farmer,buyer,logistics,warehouse,market_price,admin,product_catalog,reporting,ai_advisory}` —
one per context. A legacy combined `flyway_schema_history` may remain on upgraded
environments; it is inert (cleanup guidance: `MIGRATION_GUIDELINES.md` §6).

## Backups

Until managed HA databases land (Phase 11): nightly `mysqldump --single-transaction`
per database + binlog retention sized to the backup interval; restores rehearsed per
environment. A backup that has never been restored does not count.
