# ADR-0011 — Testing strategy: layered pyramid, real brokers over mocks, advisory coverage ratchet

- **Status**: Accepted — implemented in Phase 10
- **Date**: 2026-12-22

## Context

Before Phase 10 the platform had strong **infrastructure** tests but almost no
**business** tests: 12 test classes, all in platform libraries
(outbox/Testcontainers/ArchUnit/security plumbing), none in farm-kart-app or
notification. CI machinery was already complete (Surefire + Failsafe, JaCoCo →
SonarCloud, Checkstyle/PMD/SpotBugs, Docker available on runners). The brief
asks for unit, integration, contract, architecture, migration (both engines),
Kafka, e2e and performance testing.

## Decision

1. **A layered pyramid with explicit homes** (TESTING.md §1): unit tests beside
   the code; API contract tests as standalone MockMvc in `*-rest` (no Spring
   context — milliseconds, no mocking of the web layer itself); Kafka semantics
   against an **embedded broker** in starter-common; schema/outbox flows against
   **real engines** via Testcontainers (CI always, locally when Docker exists);
   ArchUnit as the build-time architecture layer; e2e as an executable script
   against a live stack; performance as k6 journeys with SLO thresholds.
2. **Business-critical logic gets unit tests first**: auth (token rotation,
   enumeration resistance, reset-kills-sessions, idempotent logout) and the
   payment saga's monotonic idempotency — the two places where a regression is
   a security or money bug.
3. **Broker-backed tests over mocked Kafka.** Mocks assert what we *think* the
   framework does; the embedded-broker DLT test asserts what it *actually*
   does. This decision paid for itself immediately (see Consequences).
4. **Coverage is a ratchet, not a gate** (for now): the existing 80% JaCoCo
   threshold stays advisory (`haltOnFailure=false`) because flipping it on a
   codebase at low coverage would either block all work or force test theater.
   Sonar tracks the trend; per-module hard gates are turned on as modules
   reach the bar.
5. **e2e and performance live outside Maven**: they need a running platform.
   `scripts/e2e-smoke.sh` pins the edge contract (health, 401/403/404
   behavior, auth round trip incl. revocation); `infra/perf/k6-login-and-
   browse.js` pins the starting SLOs (p95 < 500ms, errors < 1%). Phase 11
   wires both into the composed environment.

## Consequences

- **The strategy found a production bug on its first run**: spring-kafka
  3.3's `DeadLetterPublishingRecoverer` defaults to a `-dlt` topic suffix,
  while the platform provisions and documents `.DLT` companions (ADR-0006,
  init-topics.sh, 14-day retention). Poison records would have been parked on
  auto-created default-retention topics that nothing watches. The suffix is
  now pinned explicitly in `FkKafkaAutoConfiguration` and locked by
  `KafkaDeadLetterRoutingTest`.
- Test count went from 12 classes (platform-only) to 17, now covering auth,
  the saga, the public API contract and broker-level DLT semantics; `./mvnw
  test` stays fast (embedded Kafka adds ~11s to starter-common).
- Trade-offs accepted: the auth contract test validates against mocked
  services (controller+advice only — service behavior is covered separately
  in unit tests); e2e runs only where a stack exists, so CI e2e waits for
  Phase 11's compose environment.
