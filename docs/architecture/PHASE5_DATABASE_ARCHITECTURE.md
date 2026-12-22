# Phase 5 — Database Architecture (Implementation Record)

> Implemented 2026-12-22, per ADR-0005 (now Accepted). Design docs created under
> `docs/database/`: `DATABASE_ARCHITECTURE.md`, `MIGRATION_GUIDELINES.md`,
> `DATABASE_COMPATIBILITY.md`, `MYSQL_SETUP.md`, `POSTGRESQL_SETUP.md`.

## What changed and why

| # | Change | Reason |
|---|---|---|
| 1 | **Per-context Flyway histories** in the shared MySQL DB: new `ContextFlywayRunner` + `FlywayContextDescriptor` (starter-common `migration` package) replace the single `farmKartFlyway` bean's 10-location combined run; each of the 10 contexts now migrates with its own `flyway_schema_history_{context}` | Each context owns its schema evolution independently (ADR-0005 Stage 1a); one context's drift/failed migration no longer blocks the others; prerequisite for physical split and extraction |
| 2 | **Automatic legacy-history upgrade**: on first boot against a pre-split database, the runner seeds each context's history table from the combined `flyway_schema_history` (rows matched by the versions of the files in that context's location, `success = 1` only), then migrates normally. Legacy table left in place as an inert record | Zero-ops upgrade for every existing environment; nothing is ever re-applied; checksums carry over so validation keeps working |
| 3 | **`validateOnMigrate = true` platform-wide**: `FlywayMigrationDefaults` (covers farm-kart-app contexts, framework, warehouse-app) and the notification/agent `application.yml` files (prod profiles already validated) | An edited applied migration must fail fast, not drift silently (audit G-10) |
| 4 | `FlywayMigrationDefaults.loadForContext(ds, historyTable, locations…)` added; deterministic startup ordering made explicit with `@DependsOn("farmKartFlyway")` on the primary `entityManagerFactory` | Context history support; Hibernate `validate` must never race Flyway on a fresh database |
| 5 | **New `db-migration-tests` module** (Testcontainers 1.20.4; `disabledWithoutDocker`): MySQL fresh-install (10 contexts, per-history assertions, idempotent re-run), MySQL **upgrade-from-combined-history** (seeding 1:1, no re-application), PostgreSQL fresh-install + revalidate (framework, warehouse-app) | The brief's "support fresh initialization, existing upgrades, migration testing" as executable proof, not prose |
| 6 | Dormant files removed: `product-catalog…/cassandra/migration/1719504900_FARM-017.cql` (+ its README), `elasticsearch-manager/ELASTICSEARCH_INDEX_TRACKER.sql` | No Cassandra in the runtime; the ES tracker was a manual SQL ledger nothing reads (audit G-13 / ADR-0005 hygiene). ES mapping JSON stays |
| 7 | Docs: the five `docs/database/` documents; `MIGRATION.md` corrected (validate flag, per-context histories, Cassandra marked reserved); ADR-0005 → Accepted | Brief deliverables |

## Explicitly NOT done (and where it lives)

- **Physical schema-per-context split (Stage 1b)** — runbook in
  `DATABASE_ARCHITECTURE.md` §4 (atomic `RENAME TABLE` + entity catalogs per context,
  starting with the first extraction candidate). Executing it is a scheduled change
  window per context, not part of this phase: it flips every entity of a context and
  requires app+schema lockstep.
- **Vendor-split (`mysql/`/`postgresql/`) directories** — convention documented
  (`MIGRATION_GUIDELINES.md` §3); not created because no service is dual-engine
  (ADR-0005: engine per service).
- **Migration-as-deploy-job** (runtime DDL rights drop) — Phase 11.

## Impact assessment (Phase 12 template)

- **Files**: 3 new classes + 1 modified in starter-common; `FarmKartAppConfig` rewired;
  2 YAML flags; new test module (POM + 3 test classes); parent POM (module +
  Testcontainers BOM); 3 dormant files deleted; 6 docs created/updated.
- **Database impact**: no tables, columns or data touched. New empty-or-seeded history
  tables appear on first boot; the combined history becomes inert. **Nothing is
  dropped.**
- **API compatibility**: none (no REST/Kafka change).
- **Deployment impact**: none on hosts; the upgrade path is in-process and automatic.
  First boot after this change takes a few extra seconds (seeding + 10 validations).
  Risk to watch: `validateOnMigrate=true` will stop a service whose database has
  historical checksum drift — that is intended; remediation procedure in
  `MIGRATION_GUIDELINES.md` §5.
- **Rollback**: revert the change set; per-context history tables left behind are
  ignored by the old code (it reads only `flyway_schema_history`, which was never
  modified). Forward/backward safe.
- **Testing**: full reactor build + tests green (JDK 21). The 4 Testcontainers tests
  compile and are **skipped in this environment (no Docker socket access)** — they run
  in CI (`mvn verify` on ubuntu runners) and locally with Docker group access; they
  have not yet been observed passing and should be watched on the first CI run.
- **Risk**: low-medium. The seeding logic is the only novel runtime code; it is
  guarded (runs only when the legacy table exists and the context table doesn't),
  copies rather than moves, and is exercised by the upgrade-path test.

## Follow-ups queued

1. Watch the first CI run of `db-migration-tests` (first execution of the
   Testcontainers suite).
2. Stage 1b physical split for `catalog` when its extraction window is scheduled
   (ADR-0002 triggers).
3. Phase 11: migrations as a deploy job; least-privilege runtime DB users
   (documented in the setup guides).
