# Farm Kart Database Migrations

Migration conventions follow the Farm Kart `microservices_boot` pattern:
**Elasticsearch** for search (not Solr), **Flyway** for MySQL/PostgreSQL, **CQL scripts** for Cassandra.

**Engine split (FARM-033):** MySQL (`farmkart`) holds configuration, application and
login data — users, refresh_tokens, notifications, sheet_uploads, audit_logs,
processed_domain_events, event_outbox. PostgreSQL (`farmkart_app`) holds the business
read/write data — trade (vendors, products, orders, payments), farmer, buyer,
logistics, warehouse, market_price, product_catalog, reporting, ai_advisory.
References to `users(id)` from business tables are plain indexed columns: a foreign
key cannot cross database engines.

## Naming conventions

All migration folders live under **`microservices_platform/`** (same root as the Java
modules), Yagna-style: the shared main database has ONE flat folder per engine in the central
`db-migration` module; a service with its own keyspace keeps its migrations in its own module.
Database-specific SQL can never run against the wrong engine — every Flyway instance
points at exactly one engine+context directory.

| Engine | Location (inside `microservices_platform/`) | File pattern | Example |
|--------|----------|--------------|---------|
| **MySQL** (config/app/login) | `db-migration/src/main/resources/db/migration/mysql/` (flat) | `V{epoch_seconds}[__{name}].sql` | `V1740787200__FARM-004.sql`, `V1797944420.sql` |
| **PostgreSQL** (business) | `db-migration/src/main/resources/db/migration/postgresql/` (flat) |
| **PostgreSQL** (framework, warehouse_app) | owning module, keyspace-named: `framework/src/main/resources/db/migration/farmkart_framework/` | `V{epoch_seconds}[__{name}].sql` | `V1719504000__FARM-001.sql` |
| **Cassandra** (reserved — no Cassandra in the runtime today) | `{service}/src/main/resources/cassandra/migration/` | `{epoch_seconds}_{JIRA_ID}.cql` | `1740787200_FARM-100.cql` |
| **Elasticsearch** (index mappings) | `elasticsearch-manager/src/main/resources/elasticsearch/migration/` | `V{epoch_seconds}__{index_name}.json` | `V1719506000__farmkart_crops.json` |

### Rules

1. **Epoch at commit time** — Unix seconds, UTC (`date +%s`); the generator does this
   for you and bumps on same-second collisions. Never reuse a version within a
   context's history.
2. **The name part is optional** on both engines — `V{epoch}.sql` and
   `V{epoch}__{name}.sql` are equally valid (identical convention for MySQL and
   PostgreSQL; both forms covered by `db-migration-tests`).
3. **One DDL statement per file** for MySQL (non-transactional DDL); PostgreSQL files
   may batch.
4. Use `IF NOT EXISTS` / `IF EXISTS` for idempotent scripts.
5. **Applied migrations are immutable** — `validate-on-migrate: true` everywhere.

## Create a new migration

```bash
cd microservices_platform

# Named (name optional on both engines)
./mvnw migration:create -Ddatabase=mysql -Dcontext=farmer -Dname=add_kyc_document_column
./mvnw migration:create -Ddatabase=postgresql -Dcontext=business -Dname=add_price_history
./mvnw migration:create -Ddatabase=postgresql -Dcontext=framework -Dname=add_grid_view_config

# Nameless → V{epoch}.sql
./mvnw migration:create -Ddatabase=mysql -Dcontext=core
```

Contexts: `main core admin notification agent` (MySQL) · `business framework
warehouse_app` (PostgreSQL). The old domain context names (farmer, buyer, …) still
work and all map to `business`-style flat folders. The plugin refuses an
engine/context mismatch.

The short `migration:` prefix needs a one-time `~/.m2/settings.xml` entry
(`<pluginGroups><pluginGroup>com.farmkart</pluginGroup></pluginGroups>`). Otherwise
use `./mvnw com.farmkart:migration-maven-plugin:create …` or the wrapper
`./scripts/create-migration.sh mysql farmer [name]`.

## Layout — one central module

All Flyway SQL lives in the `db-migration` module; write every new migration here:

```
microservices_platform/
├── db-migration/src/main/resources/db/migration/
│   ├── mysql/                              ← farmkart (main) schema, FLAT:
│   │   └── V{epoch}__FARM-xxx.sql             core, farmer, buyer, logistics,
│   │                                          warehouse, market_price, admin,
│   │                                          product_catalog, reporting, ai_advisory
│   └── postgresql/                         ← farmkart_app (business) schema, FLAT
├── notification/src/main/resources/db/migration/mysql/     ← farmkart_notification DB
├── agent/src/main/resources/db/migration/mysql/            ← farmkart_agent DB
├── framework/src/main/resources/db/migration/farmkart_framework/
└── warehouse/src/main/resources/db/migration/farmkart_warehouse_app/
```

Apps that run Flyway (farm-kart-app, notification, agent) depend on `db-migration`,
farm-kart-app runs TWO Flyways: one over `classpath:db/migration/mysql` (config/auth,
default `flyway_schema_history`; split-era per-context history tables are merged back
automatically on first boot, nothing re-applies) and one over
`classpath:db/migration/postgresql` (business data in `farmkart_app`). Services with
their own keyspace point Flyway at their module's folder — the framework and
warehouse_app folders are keyspace-named so no location is a classpath prefix of
another when several jars share farm-kart-app's classpath.

## Flyway configuration (all services)

```yaml
spring:
  flyway:
    enabled: true
    baseline-on-migrate: true
    validate-on-migrate: true   # drift fails fast (ADR-0005); never ship with this off
    out-of-order: true
    locations: classpath:db/migration/mysql   # own-keyspace service: its module-local folder
```

Programmatic Flyway (farm-kart-app + framework + warehouse-app) uses
`FlywayMigrationDefaults` in `starter-common`.

Local Postgres setup: `sudo -u postgres createdb -O farmkart farmkart_app` (one-time;
mirrors farmkart_framework / farmkart_warehouse_app). On first boot after FARM-033 the
MySQL side drops the moved business tables and Postgres recreates them empty with
seeds; mandi prices re-ingest from data.gov.in. Full details and authoring rules: `docs/database/` (architecture, guidelines, engine
compatibility, MySQL/PostgreSQL setup).
