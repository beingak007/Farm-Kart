# Phase 6 — Distributed System Communication (Implementation Record)

> 2026-12-22. What changed, why, and what was deliberately not done. Companion
> reference: `EVENT_COMMUNICATION.md`. Decisions: ADR-0004 (amended + implemented),
> ADR-0006 (implemented in part). Includes the same-day database addendum
> (PostgreSQL naming parity + engine-first migration layout + generator).

## A. Starting point (verified, not assumed)

- Sync/async split already correct: REST via gateway for request/response, Kafka for
  cross-context effects; the only service→service sync edge is agent → farm-kart-app.
- `DomainEventPublisher` sent after-commit: ghost events impossible, **lost events
  possible** (crash between commit and send) — the dual-write gap this phase closes.
- Idempotent consumers existed (`DurableEventGuard` + per-service stores). No retry
  tuning, no DLQs, no event versioning, no correlation propagation.
- `NotificationService` injected a `KafkaTemplate` it never used (dead code).
- No `@Scheduled`/`@EnableScheduling` anywhere (the outbox relay had to bring its own).
- 32 topics in `init-topics.sh`; 16 of them without any producer/consumer in code.

## B. Changes

| # | Change | Where |
|---|---|---|
| 1 | Transactional outbox: `OutboxEventWriter`, `OutboxRelay` (SKIP LOCKED poller, poison-row parking, 7-day purge), `FkOutboxAutoConfiguration` (property-gated, brings `@EnableScheduling`) | `starter-common` `outbox` package |
| 2 | `event_outbox` table (core context) | `V1797943284__FARM-026_event_outbox.sql` |
| 3 | `DomainEventPublisher`: outbox mode when the writer bean exists; direct after-commit mode otherwise; both attach version/correlation headers | `starter-common` |
| 4 | Consumer retry + DLT: `DefaultErrorHandler` bean (1s/2s/4s, then `<topic>.DLT`), `ErrorHandlingDeserializer` in consumer configs | `FkKafkaAutoConfiguration`; farm-kart-app + notification yml |
| 5 | `.DLT` companion topics (14-day retention) | `infra/kafka/scripts/init-topics.sh` |
| 6 | Event versioning + correlation as Kafka headers (`FkEventHeaders`) — ADR-0004 amended from envelope fields to headers (zero wire churn) | `farm-kart-contracts` |
| 7 | Saga step 1: `OrderPaymentStatusConsumer` (`farmkart-order-saga` group) — paymentStatus PENDING→PAID/FAILED monotonic, PLACED→CONFIRMED on success | farm-kart-app services |
| 8 | `FkTopics` restructured into live (16) / reserved-with-owner (16) sections; constants unchanged | `farm-kart-contracts` |
| 9 | Dead `KafkaTemplate` removed from `NotificationService`; new ArchUnit rule bans `KafkaTemplate` outside starter-common | notification; `architecture-tests` (9 rules now) |
| 10 | Tests: `OutboxFlowTest` (happy path + transient-failure retry + untrusted-type parking, Testcontainers MySQL, mocked KafkaTemplate) | `db-migration-tests` |
| 11 | Docs: `EVENT_COMMUNICATION.md` (ownership + guarantees), README event section, ADR updates | docs |

New yml: `farmkart.outbox.enabled: true` (farm-kart-app only; a type-mapping entry for
`PaymentFailedEvent` was also added — the saga consumer newly reads that topic and old
messages may carry pre-move FQCNs).

## C. Deliberate non-changes

- **No outbox for notification/agent** — they publish nothing; the property gate makes
  enabling later a migration + one yml line.
- **Saga timeout-cancel + stock release deferred** — needs `PENDING_PAYMENT`, a PSP
  integration and a stock reservation model that don't exist; inventing them here would
  change business behaviour beyond this phase's mandate (recorded in ADR-0006).
- **Saga consumer skips `DurableEventGuard`** — the guard's store is keyed by event id
  alone and the in-process audit consumer already claims these ids; monotonic updates
  are the correct idempotency here. Guard API grows a consumer dimension when needed.
- **Distributed tracing deferred to Phase 8** — correlation header now, W3C trace
  context with the observability stack.
- **Reserved topics kept, not deleted** — deleting public constants breaks contract
  consumers for zero risk reduction; they are clearly fenced + owner-annotated.

## D. Database addendum (same day): PostgreSQL parity, engine-first layout, generator

Requested as brief §10. Already in place from Phase 5: PG 16 + flyway-database-postgresql,
independent per-datasource Flyway, epoch naming, Testcontainers fresh/upgrade suites,
`DATABASE_COMPATIBILITY.md`. Added now:

1. **Engine-first migration layout** — every location is
   `db/migration/{mysql|postgresql}/{context}/` (14 directories moved via `git mv`;
   Flyway history records versions, not paths, so applied environments are
   unaffected). All configs/ymls/tests re-pointed; `ContextFlywayRunner` now also
   recognises the nameless `V<epoch>.sql` form.
2. **Migration generator** — new `migration-maven-plugin` (reactor module, goal
   `migration:create`): picks the UTC epoch version, bumps on collision, optional
   `-Dname`, refuses engine/context mismatches. `scripts/create-migration.sh` is now a
   thin wrapper over it. Short-prefix use needs `<pluginGroup>com.farmkart</pluginGroup>`
   in `~/.m2/settings.xml` (configured on this machine).
3. **Maven wrapper** added (`./mvnw`, script-only, pinned to Maven 3.9.9 — the old
   system Maven 3.6.3 never wrote plugin-prefix metadata).
4. **Tests** — `MigrationNamingConventionTest` (MySQL 8 **and** PG 16): named +
   nameless forms apply in epoch order; duplicate versions rejected; edited applied
   files fail checksum validation; concurrent `migrate()` is serialized by Flyway's
   lock. Fresh-install/upgrade/history-isolation were already covered.
5. **Docs** — MIGRATION.md, README, DATABASE_ARCHITECTURE, MIGRATION_GUIDELINES,
   DATABASE_COMPATIBILITY (+ default-values and engine-function rows), ADR-0005
   amendment.

## E. Verification

- `./mvnw clean install` (Java 21, Maven 3.9.9): BUILD SUCCESS; all unit tests green;
  9/9 ArchUnit rules pass.
- Testcontainers suites (`MySqlContextMigrationTest`, `PostgresMigrationTest`,
  `OutboxFlowTest`, `MigrationNamingConventionTest`) compile and auto-skip without
  Docker — **they have not yet run in this environment**; first CI run (or a local
  `mvn -pl db-migration-tests test` with Docker) is the watch item.
- Generator smoke-tested end to end (named, nameless, mismatch refusal) with files
  removed afterwards.
