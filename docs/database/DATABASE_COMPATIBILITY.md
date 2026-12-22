# FARMKART — MySQL ↔ PostgreSQL Compatibility

> Phase 5 — 2026-12-22. The platform runs **both** engines (MySQL for commerce +
> notification + agent; PostgreSQL for framework + warehouse-app). Strategy first,
> differences second.

## 1. Strategy (ADR-0005 — honest scope)

1. **One service, one engine, chosen deliberately.** No service promises to run on
   both engines unless its service card documents that requirement and it carries the
   vendor-split migration layout plus a dual-engine Testcontainers matrix
   (`MIGRATION_GUIDELINES.md` §3). Today: **no service is dual-engine.**
2. **Business code stays engine-neutral anyway** — not to promise portability, but to
   keep the *option* cheap: JPQL/criteria/Spring Data derived queries over native SQL;
   native SQL only in migrations and `*-repository` classes, never in services;
   pagination via `Pageable`, never hand-built `LIMIT` strings.
3. **A feature that depends on engine-specific behavior is allowed** (e.g. PostgreSQL
   `DOUBLE PRECISION` geo columns in warehouse-app, MySQL `ON DUPLICATE KEY` upserts if
   introduced) — it just pins that service's engine, and the service card must say so.

## 2. Differences that bite (write migrations with this table open)

| Area | MySQL 8 | PostgreSQL 16 | FARMKART rule |
|---|---|---|---|
| UUID | `CHAR(36)` (or `BINARY(16)`); no native type | native `UUID` | store as `CHAR(36)` strings where portability matters (JWT ids, event ids already do) |
| JSON | `JSON` (binary-validated, functional indexes via generated columns) | `JSONB` (indexable with GIN) | fine to use per engine; never query JSON paths from shared business code |
| Auto-increment | `AUTO_INCREMENT` | `GENERATED … AS IDENTITY` (sequences) | JPA `GenerationType.IDENTITY` maps to both — keep using it |
| Booleans | `TINYINT(1)` alias `BOOLEAN` | true `BOOLEAN` | declare `BOOLEAN` in DDL on both; JPA `Boolean` maps cleanly |
| Timestamps | `DATETIME(6)` (no TZ), `TIMESTAMP` (epoch-limited, TZ-converting) | `TIMESTAMPTZ` / `TIMESTAMP` | store UTC instants: MySQL `DATETIME(6)` / PG `TIMESTAMPTZ`; entities use `java.time.Instant`; servers run UTC |
| Index creation | `CREATE INDEX` locks vary; online DDL via `ALGORITHM=INPLACE` | `CREATE INDEX CONCURRENTLY` (non-transactional!) | big-table indexes get their own migration file; PG concurrent indexes must be the only statement in the file |
| Unique constraints & NULLs | multiple NULLs allowed in unique index | same (`NULLS DISTINCT` default) | consistent; don't rely on `NULLS NOT DISTINCT` (PG-only) |
| Foreign keys | enforced (InnoDB) | enforced; also supports `DEFERRABLE` | don't use deferrable FKs (PG-only); no cross-context FKs at all |
| Text/numeric types | `VARCHAR(n)`, `TEXT`, `DECIMAL(p,s)`, no native arrays | `TEXT` unbounded is idiomatic, `NUMERIC`, arrays exist | prefer explicit `VARCHAR(n)` + `DECIMAL(p,s)` in both; money is always `DECIMAL(12,2)` (already the convention); no PG arrays in shared models |
| Pagination | `LIMIT n OFFSET m` | `LIMIT n OFFSET m` (also `FETCH FIRST`) | always Spring Data `Pageable`; keyset pagination for hot feeds (both engines support it) |
| Upsert | `INSERT … ON DUPLICATE KEY UPDATE` | `INSERT … ON CONFLICT (…) DO UPDATE` | syntax incompatible — upserts live only in migrations/repository native SQL, per engine |
| Default values | literals + limited expressions (`DEFAULT (expr)` 8.0.13+); `ON UPDATE CURRENT_TIMESTAMP` exists | full expression defaults; no `ON UPDATE` clause | prefer app-set values (`@PrePersist`/`Instant.now()`); keep DDL defaults to literals and `CURRENT_TIMESTAMP`; never rely on `ON UPDATE CURRENT_TIMESTAMP` |
| Engine functions | `NOW(6)`, `UTC_TIMESTAMP()`, `JSON_EXTRACT`, `GROUP_CONCAT` | `now()`, `jsonb_*`, `gen_random_uuid()`, `string_agg` | engine functions only inside that engine's migration files or per-engine native queries — never in JPQL or shared code |
| DDL in transactions | **non-transactional** (implicit commit per DDL) | transactional DDL | MySQL migrations: one DDL per file (a failed multi-DDL file leaves partial state); PG files may batch |
| Isolation default | REPEATABLE READ (InnoDB) | READ COMMITTED | don't assume either in code; lock explicitly (`@Lock`/`SELECT … FOR UPDATE`) where it matters (stock reservation will) |
| Case sensitivity | table names follow filesystem (`lower_case_table_names`) | identifiers folded to lower unless quoted | all identifiers lowercase snake_case, never quoted — already the convention |

## 3. Known engine-pinned features (inventory)

| Feature | Engine pinned | Where |
|---|---|---|
| Warehouse live-location `DOUBLE PRECISION` columns | PostgreSQL | `db/migration/postgresql/warehouse_app/V1797916515__…` |
| Framework grid metadata (`fk_models`/`fk_views`) | PostgreSQL | framework module |
| `CREATE TABLE … LIKE` in the history split seeding | MySQL | `ContextFlywayRunner` (used only on the shared MySQL DB by design) |

Anything added to this list needs a line in the owning service's card in
`docs/architecture/SERVICE_BOUNDARIES.md`.
