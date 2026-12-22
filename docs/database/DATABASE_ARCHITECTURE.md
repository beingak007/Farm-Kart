# FARMKART — Database Architecture

> Phase 5 — 2026-12-22. Companion to ADR-0005. Setup guides:
> `MYSQL_SETUP.md`, `POSTGRESQL_SETUP.md`; authoring rules: `MIGRATION_GUIDELINES.md`;
> engine differences: `DATABASE_COMPATIBILITY.md`.

## 1. Database inventory and ownership

| Database | Engine | Owner (bounded contexts) | Flyway history | Migration locations |
|---|---|---|---|---|
| `farmkart` | MySQL 8 | core (identity/ordering/payments/vendor/sheets) + farmer, buyer, logistics, warehouse, market-price, admin, product-catalog, reporting, ai-advisory | **one per context**: `flyway_schema_history_{context}` (Stage 1a, implemented) | `db/migration/mysql/{context}/` in each `*-repository` module |
| `farmkart_framework` | PostgreSQL 16 | framework (metadata/grid engine) | default `flyway_schema_history` | `db/migration/postgresql/framework/` |
| `farmkart_warehouse_app` | PostgreSQL 16 | fulfillment (warehouse app side: photos, ratings, comments, live geo) | default | `db/migration/postgresql/warehouse_app/` |
| `farmkart_notification` | MySQL 8 | notification service | default | `db/migration/mysql/notification/` |
| `farmkart_agent` | MySQL 8 | agent service | default | `db/migration/mysql/agent/` |
| Elasticsearch `farmkart_crops` | ES 8 | catalog search projection (rebuildable from MySQL) | n/a | mapping JSON in `elasticsearch-manager/` |
| Redis | 7 | cache / OTP / JWT revocation (volatile, TTL-based) | n/a | n/a |

**Ownership rules (enforced):**
- A context's tables are written and read only by that context's repositories
  (ArchUnit: no cross-context class dependencies; migration review: no cross-context
  foreign keys — none exist today).
- Cross-context data access happens via the owning context's API or by consuming its
  events (reporting/admin pattern).
- Engines are chosen per database, deliberately (ADR-0005). There is **no** global
  requirement that a service run on both engines; see `DATABASE_COMPATIBILITY.md`.

## 2. Migration machinery

- **Flyway everywhere**, shared defaults in `starter-common`
  (`FlywayMigrationDefaults`): `baselineOnMigrate=true`, `outOfOrder=true`,
  **`validateOnMigrate=true`** (since Phase 5 — drift fails fast).
- **Shared MySQL database** (`farmkart`): `ContextFlywayRunner` (starter-common) runs
  one Flyway per context with its own history table. Upgrade from the pre-split
  combined history is automatic: on first boot the runner seeds each
  `flyway_schema_history_{context}` from the legacy `flyway_schema_history` by
  matching the versions of the files in that context's location, so **nothing is
  re-applied and checksums keep validating**. The legacy table remains as an inert
  record (safe to drop manually once all environments are past the split).
- **Single-owner databases** (framework, warehouse-app, notification, agent): plain
  Flyway with the default history table; notification/agent via Spring Boot config,
  framework/warehouse-app via programmatic beans.
- JPA runs `ddl-auto: validate` everywhere — Hibernate never creates or alters schema.

## 3. Verification (db-migration-tests, Testcontainers)

| Path | Test |
|---|---|
| Fresh install, shared MySQL (10 contexts) | `MySqlContextMigrationTest.freshInstall…` — empty DB → all contexts migrate, per-context histories correct, second run is a validated no-op |
| **In-place upgrade** from combined history | `MySqlContextMigrationTest.upgradeFromCombinedHistory…` — old-style combined migrate, then the split runner: histories seeded 1:1, nothing re-applied, legacy table intact |
| Fresh install, PostgreSQL (framework, warehouse-app) | `PostgresMigrationTest` — migrate from zero + re-validate |

Tests skip automatically when Docker is unavailable and run in CI (`mvn verify`).

## 4. Evolution stages (ADR-0005)

### Stage 1a — independent schema evolution (DONE, Phase 5)
Per-context Flyway histories in the shared instance; validation on; dormant stores
removed (unused Cassandra CQL, manual ES tracker SQL).

### Stage 1b — physical schema-per-context (runbook, executed per context when scheduled)
Move a context's tables into its own MySQL schema (`fk_{context}`) in the same
instance. Per context:
1. `CREATE DATABASE fk_{context}` + application user grants.
2. Expand: new Flyway context location `db/migration/mysql/{context}/` continues; the move
   itself is an ops script of atomic `RENAME TABLE farmkart.t TO fk_{context}.t`
   statements (MySQL cross-schema rename is metadata-only: fast, no copy, keeps data).
3. Entities gain explicit catalogs (`@Table(catalog = "fk_{context}")`) released
   together with the rename window; context Flyway re-pointed at the new schema with
   its history table moved by the same script.
4. Contract: expand-and-contract with a maintenance window per context (the rename is
   seconds, but app version and schema must flip together).
Order: start with the first extraction candidate (catalog), then fulfillment; the rest
only when touched. **Not a one-shot big bang.**

### Stage 2 — instance-per-service (at extraction)
An extracted service takes its `fk_{context}` schema to a dedicated instance:
replicate → dual-write window → cut reads → decommission source. Engine choice is
re-confirmed in the service card at that moment.

## 5. Availability posture (current, honest)

Single MySQL and single PostgreSQL instances are the platform's largest availability
risks (audit B-3). This phase changes *ownership and evolution*, not availability;
managed/HA databases are Phase 11 (deployment) scope. Until then: backups per
`MYSQL_SETUP.md`/`POSTGRESQL_SETUP.md`, and the restore path is part of any
environment's definition of done.
