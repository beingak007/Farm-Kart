# Phase 3 — Maven Multi-Module Restructuring (Implementation Record)

> Implemented 2026-12-22, per ADR-0004 and `DEPENDENCY_ANALYSIS.md` §6.
> Build verified: `mvn clean install -DskipTests` green (JDK 21),
> `mvn test` green across the reactor, all 5 ArchUnit guardrail tests passing.

## What changed and why

| # | Change | Reason |
|---|---|---|
| 1 | New **`farm-kart-contracts`** module: `FkTopics`, `FkBaseEvent` and all 14 domain event records moved from `starter-common` (package `com.farmkart.starter.common.events` → `com.farmkart.contracts.events`), moved with `git mv` to preserve history | Event contracts are business-owned wire contracts; in starter-common every event change rebuilt all deployables (gap G-12). The module has **zero dependencies** — consuming a contract no longer drags in Spring/Kafka/Redis/JWT |
| 2 | `FkBaseEvent` lost its `FkServiceNameEnum` convenience constructor; all 16 publisher call sites now pass the pre-existing `*ServiceConstants.SERVICE_ORIGIN` **String** constants | Keeps the contracts module dependency-free. Wire format unchanged (`serviceOrigin` was already serialized as the same string) |
| 3 | Deleted `EventProcessingGuard` (in-memory, dev-only) and its auto-configured bean, plus the vestigial `EnableDomainEvents` annotation | Unused by any consumer; its existence was misleading next to the durable guards (audit G-05) |
| 4 | **`DurableEventGuard` de-duplicated**: single implementation now in `starter-common` (`com.farmkart.starter.common.events`) over a new `ProcessedEventStore` interface; auto-configured only when a service contributes a store (`@ConditionalOnBean`). notification and admin each keep a thin `JpaProcessedEventStore` adapter over their own `processed_domain_events` table/repository | Two identical copies drifted independently (audit §4). Behaviour preserved: same transaction boundary, same exists→run→save flow, same `DataIntegrityViolationException` concurrent-duplicate handling, same per-service storage |
| 5 | New **`architecture-tests`** module (ArchUnit 1.3.0, runs in `mvn verify`/`test`) | Freezes today's clean boundaries by machine (gap G-06): see rules below |
| 6 | Parent POM: new modules registered; `farm-kart-contracts` added to `dependencyManagement`; nine `*-services` POMs now declare `farm-kart-contracts` | Standard version management; explicit dependencies where imports exist |
| 7 | farm-kart-app consumer config gained a `spring.json.type.mapping` bridge (old event FQCNs → new classes) | The app's `JsonDeserializer` resolves types from **message type headers**; messages produced before this change carry `com.farmkart.starter.common.events.*` FQCNs. The bridge keeps them deserializable; new FQCNs resolve natively. Notification is unaffected (`spring.json.use.type.headers: false`). Remove the bridge once topic retention has aged out pre-change messages |

## ArchUnit rules now enforced (architecture-tests)

1. **Domains do not depend on other domains** (11 bounded-context packages, pairwise).
2. **Platform libraries (`starter`, `common`) never depend on business code** (domains,
   core app packages, framework).
3. **Contracts depend only on the JDK.**
4. **Domains do not reach into core-app internals** (`com.farmkart.{rest,service,repository,client}`).
5. **Controllers do not use JPA entities** — *frozen rule*: the one pre-existing
   violation (`CropController` returning `ApiResponse<List<CropCategory>>`) is recorded
   in `architecture-tests/src/test/resources/frozen-violations/` and tolerated; any NEW
   violation fails the build. Fixing the frozen case is Phase 4 work (DTO for crop
   categories).

Known debt deliberately NOT blocked by rules yet (tracked for later phases):
- `FkApiRoleRegistry` in starter-common names domain URL paths as string literals
  (no class dependency, so rule 2 passes) — moves to per-service authorization in
  Phase 9 (ADR-0007).
- `CommonRestConfig` component-scans core-app packages via string literals — dissolves
  when authorization/config ownership moves (Phase 9) or at core-app refactoring (Phase 4).
- `SmsGateway` stays in starter-common: it is genuinely shared today (core OTP login
  *and* notification delivery). It moves to Notification when OTP SMS is routed through
  the notification service (Phase 6/7 work), not before.
- Direct `KafkaTemplate` use (e.g. `NotificationService`) will be banned when the
  transactional outbox lands (Phase 6, ADR-0004 §3).

## Impact assessment (per the transformation brief's Phase 12 template)

- **Files affected**: 16 moved (git mv), 4 deleted, 6 added, ~25 edited (imports/POMs).
- **Dependencies affected**: nine `*-services` modules + parent; no new third-party
  dependencies except ArchUnit (test scope).
- **Database impact**: none (no schema or migration changes).
- **API compatibility**: REST APIs unchanged. Kafka JSON payloads unchanged; type-header
  FQCN change bridged (change #7). `flyway_schema_history`, topics, consumer groups
  untouched.
- **Deployment impact**: none beyond normal redeploy; no config changes required on
  hosts (the type-mapping ships inside the app's `application.yml`).
- **Rollback**: single revert of this change set restores the previous structure; the
  type-mapping bridge is forward-and-backward safe because payload shapes are identical.
- **Risk**: low. Full reactor build + tests green; behaviourally the only runtime deltas
  are (a) the deleted unused in-memory guard bean and (b) guard beans now created by
  auto-configuration instead of `@Service` scanning — verified by the
  `@ConditionalOnBean(ProcessedEventStore)` wiring and compile-time injection in both
  consumers.

## Follow-ups queued

1. Phase 4: fix the frozen `CropController` entity leak; document package-structure
   target per service. **Done 2026-12-22** — see `SERVICE_INTERNAL_STRUCTURE.md`;
   the freeze store is gone and all ArchUnit rules are strict.
2. Phase 5: schema-per-context + per-context Flyway histories (ADR-0005).
3. Phase 6: transactional outbox + DLT; then ban direct `KafkaTemplate` use via a new
   ArchUnit rule; trim unpublished `FkTopics` constants.
4. Phase 9: move authorization rules out of `FkApiRoleRegistry`; then tighten ArchUnit
   rule 2 to also forbid domain *literals* in platform packages.
