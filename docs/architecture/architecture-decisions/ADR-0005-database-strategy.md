# ADR-0005 — Database strategy: schema-per-context now, instance-per-service on extraction, engine chosen per service

- **Status**: Accepted — Stage 1a implemented 2026-12-22 (Phase 5): per-context Flyway
  histories with automatic legacy-history seeding (`ContextFlywayRunner`),
  `validateOnMigrate=true` platform-wide, dormant Cassandra/ES-tracker files removed,
  Testcontainers migration tests (`db-migration-tests`). Physical schema split
  (Stage 1b) is a per-context runbook in `docs/database/DATABASE_ARCHITECTURE.md` §4.
- **Date**: 2026-12-22

## Context

Ten domains share MySQL `farmkart` with one Flyway history (single programmatic bean,
ten locations), though table ownership is already clean. Four other databases exist
(framework PG, warehouse-app PG, notification MySQL, agent MySQL). Platform-wide Flyway
runs `validateOnMigrate=false` + `outOfOrder=true`. The brief asks for
database-per-service and PostgreSQL+MySQL support.

## Decision

1. **Stage 1 — logical separation**: one MySQL **schema per context**
   (`fk_identity`, `fk_catalog`, `fk_ordering`, …) in the existing instance; one Flyway
   bean + history table per schema; migration directories stay per-context, under an
   engine-first root (`db/migration/{mysql|postgresql}/{context}/` — amended 2026-12-22
   from the originally sketched `{context}/{vendor}` nesting: naming the engine at the
   top level guarantees engine-specific SQL cannot be pointed at the wrong database,
   and the move itself was history-safe since Flyway records versions, not paths).
   Cross-schema FKs remain forbidden (status quo, now enforced by migration review + a
   CI check). New files come from the `migration-maven-plugin` generator
   (`./mvnw migration:create -Ddatabase=… -Dcontext=… [-Dname=…]`), which enforces the
   epoch naming convention — the `__name` suffix being optional on both engines — and
   version uniqueness per context.
2. **Extraction — physical separation**: an extracted service moves its schema to its
   own instance via expand-and-contract (replicate → dual-write window → cut reads →
   drop source), never a dump-and-pray weekend migration.
3. **Engines are a per-service decision**, recorded in the service card: MySQL stays for
   core/notification/agent; PostgreSQL stays for framework/warehouse-app. **No global
   dual-engine portability requirement**: a service supports both engines only when a
   deployment requirement is documented, and then with a sibling context directory
   under the other engine root (`db/migration/{mysql|postgresql}/{context}/`) and a
   Testcontainers matrix for both.
4. **Flyway settings**: `validateOnMigrate=true` platform-wide (drift must fail fast);
   `outOfOrder=true` kept (epoch versions, parallel branches) and documented; applied
   migrations are immutable; rollbacks are forward fixes.
5. **Hygiene**: dormant Cassandra CQL and the manual ES tracker SQL are removed;
   Elasticsearch mappings live with Catalog and are applied by a startup/CI job.
6. Fresh-install and upgrade paths are both CI-tested (empty DB migrate-from-zero; and
   baseline + incremental on a seeded DB).

## Consequences

- Database-per-service is reached in two low-risk steps instead of one big one; the
  shared-instance SPOF remains until managed/HA databases arrive (deployment phase).
- Honest scope on objective 8: engine *coexistence* platform-wide, engine *portability*
  only where justified — avoids double-testing every service forever.
- `validateOnMigrate=true` may surface historical drift when first enabled; fixing that
  drift is part of the Stage 1 work, not a reason to keep validation off.
