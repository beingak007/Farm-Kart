# FARMKART — Migration Guidelines

> Phase 5 — 2026-12-22. How to write, version, test and (never) roll back database
> migrations. Replaces the migration sections of tribal knowledge; `MIGRATION.md` at
> the repo root stays the quick reference.

## 1. Authoring a migration

Generate the file with the migration generator (a Maven plugin in the reactor,
`migration-maven-plugin`). It picks the epoch version, bumps it if taken, writes the
file into the right engine/context directory, and refuses engine/context mismatches:

```bash
cd microservices_platform
# Named migration (name is optional on both engines)
./mvnw migration:create -Ddatabase=mysql -Dcontext=farmer -Dname=add_kyc_document_column
#   → farmer/farmer-repository/src/main/resources/db/migration/mysql/farmer/V<epoch>__add_kyc_document_column.sql
# Nameless form
./mvnw migration:create -Ddatabase=postgresql -Dcontext=framework
#   → framework/framework-repository/src/main/resources/db/migration/postgresql/framework/V<epoch>.sql
```

The short `migration:` prefix needs a one-time entry in `~/.m2/settings.xml`
(`<pluginGroups><pluginGroup>com.farmkart</pluginGroup></pluginGroups>`); without it,
use the fully qualified `./mvnw com.farmkart:migration-maven-plugin:create …` or the
`./scripts/create-migration.sh` wrapper at the repo root.

Rules (unchanged conventions, now with enforcement):

1. **Versions are commit-time epoch seconds** (UTC, `date +%s`), identical on both
   engines: `V1766400000__FARM-123_desc.sql`, or nameless `V1766400000.sql` (the
   `__name` part is optional; both forms are tested in `MigrationNamingConventionTest`).
   Epochs avoid version collisions between parallel branches; `outOfOrder=true` lets a
   later-merged older epoch still apply. Versions are unique per context history —
   never reuse one; the generator bumps automatically on same-second collisions.
2. **One concern per file**; prefer one DDL statement for engines that can't run DDL
   transactionally (MySQL).
3. **Idempotent guards** (`IF NOT EXISTS` / `IF EXISTS`) are encouraged but are a
   seatbelt, not a license to re-run.
4. **Applied migrations are immutable.** `validateOnMigrate=true` platform-wide means
   an edited applied file fails every environment at startup. Fix forward instead.
5. **Rollback = forward fix.** Write a new migration that undoes/corrects (expand-and-
   contract for anything breaking: add new column → backfill → switch code → drop old
   column in a later release). Never `flyway undo`, never hand-edit history.
6. **No cross-context references.** A migration in `db/migration/mysql/farmer/` may only
   touch farmer tables; foreign keys across contexts are forbidden (audit-verified
   zero today; keep it that way — reviews must reject them).
7. **History tables are Flyway's.** Never insert/update/delete history rows by hand.
   The one sanctioned exception is `ContextFlywayRunner`'s automated legacy split seed.

## 2. Where migrations live (engine-first layout)

Every migration directory names its engine explicitly —
`db/migration/{mysql|postgresql}/{context}/` — so database-specific SQL can never run
against the wrong engine (each Flyway instance points at exactly one engine+context
location, and the generator validates the pair):

| Target | Location | History table |
|---|---|---|
| Shared MySQL `farmkart` | `{module}-repository/src/main/resources/db/migration/mysql/{context}/` | `flyway_schema_history_{context}` |
| framework (PG) | `framework-repository/.../db/migration/postgresql/framework/` | `flyway_schema_history` |
| warehouse-app (PG) | `warehouse-repository/.../db/migration/postgresql/warehouse_app/` | `flyway_schema_history` |
| notification (MySQL) | `notification-repository/.../db/migration/mysql/notification/` | `flyway_schema_history` |
| agent (MySQL) | `agent-repository/.../db/migration/mysql/agent/` | `flyway_schema_history` |

Moving a migration file never disturbs applied history: Flyway records
version/description/checksum, not location (the 2026-12 move from
`db/migration/{context}` to the engine-first layout changed nothing in any history
table).

## 3. Dual-engine contexts

Per ADR-0005 there is **no global dual-engine requirement** — each context runs on
exactly one engine today. If a context ever needs to support both engines, give it a
sibling directory under the other engine root:

```
db/migration/
├── mysql/farmer/        V{epoch}__FARM-xxx.sql
└── postgresql/farmer/   V{epoch}__FARM-xxx.sql   ← same version numbers, same logical change
```

- Point each engine's Flyway/datasource at its own location; never list both
  locations on one Flyway instance.
- Keep **version numbers identical** across engines for the same logical change.
- Add that context to `db-migration-tests` for **both** containers; the test matrix is
  the gate for calling the context dual-engine.
- Write engine-specific SQL in these files freely; keep engine-specific SQL **out of
  JPQL/business code** (see `DATABASE_COMPATIBILITY.md` for the differences list).

## 4. Testing migrations

`db-migration-tests` (Testcontainers; auto-skips without Docker, runs in CI):

- **Fresh install**: every database must migrate from an empty instance.
- **Upgrade**: the shared-MySQL split path is covered; when you add a risky data
  migration, add an upgrade-shaped test (seed old state → migrate → assert).
- **Re-run**: a second `migrate()` must be a validated no-op.
- **Naming convention parity** (`MigrationNamingConventionTest`, MySQL 8 + PG 16):
  named and nameless forms apply in epoch order on both engines; duplicate versions
  are rejected; an edited applied file fails checksum validation; concurrent
  `migrate()` calls are serialized by Flyway's lock (each migration applies once).
- **Outbox flow** (`OutboxFlowTest`): see `docs/architecture/EVENT_COMMUNICATION.md`.

Run locally: `cd microservices_platform && JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 mvn -pl db-migration-tests test`
(needs Docker socket access).

## 5. When validation fails at startup

`validateOnMigrate=true` will stop a service whose applied checksums don't match the
files. That is the point. Diagnose:

1. `SELECT version, script, checksum FROM <history table>` vs the file in git history.
2. If the **file** was edited after being applied: revert the file (and ship the change
   as a new migration).
3. If the **database** was hand-modified or the drift is accepted history: run
   `flyway repair` against that database deliberately (realigns checksums, removes
   failed rows) — as an operator action, recorded in the change log, never automated.

## 6. Fresh environments vs upgrades (shared MySQL)

Both paths are automatic — no ops steps:
- Empty database → each context migrates from zero with its own history.
- Pre-split database (single combined `flyway_schema_history`) → on first boot the
  runner seeds per-context histories from it; the combined table stays behind as an
  inert record. Optional cleanup once every environment is past the split:
  `RENAME TABLE flyway_schema_history TO zz_flyway_schema_history_pre_split;` (keep a
  while, then drop).
