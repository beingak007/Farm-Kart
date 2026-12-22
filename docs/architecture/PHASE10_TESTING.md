# Phase 10 — Testing (Implementation Record)

> 2026-12-22. What was audited, added and deliberately deferred.
> Conventions: `TESTING.md`. Decision: ADR-0011.

## A. Evaluation per brief item

| Brief item | Audit result | Action |
|---|---|---|
| Unit testing | Platform libraries covered; **zero tests on business logic** | `AuthServiceTest` (10), `OrderPaymentStatusConsumerTest` (6) |
| Integration testing | Testcontainers suites exist (CI-run); no broker-level test runnable without Docker | `KafkaDeadLetterRoutingTest` on an embedded broker |
| API contract testing | None | `AuthControllerContractTest` (5): envelope, status codes, validation |
| Architecture testing | 11 ArchUnit rules (Phases 3–9) | Kept (evaluated) |
| DB migration testing (both engines) | `MySqlContextMigrationTest` + `PostgresMigrationTest` + naming/duplicate/checksum/concurrency suite | Kept; runs in CI (Docker) |
| PG/MySQL Testcontainers | In place with `disabledWithoutDocker` | Kept |
| Kafka integration testing | Outbox→Kafka via Testcontainers only | Embedded-broker DLT test added — **found a real bug** (below) |
| e2e testing | None | `scripts/e2e-smoke.sh` (edge contract, auth/RBAC/revocation round trip) |
| Performance testing | None | `infra/perf/k6-login-and-browse.js` with starting SLOs |

## B. The bug the phase found

spring-kafka 3.3's `DeadLetterPublishingRecoverer` publishes to `<topic>-dlt`
by default; the platform provisions and documents `<topic>.DLT` (ADR-0006,
init-topics.sh with 14-day retention, Prometheus DLT alert matches `.DLT`).
Every poison record would have landed on an unprovisioned, unwatched,
default-retention topic. Fixed by pinning the resolver to `topic + ".DLT"` in
`FkKafkaAutoConfiguration`; `KafkaDeadLetterRoutingTest` now locks key,
payload, correlation-header and original-topic-header preservation plus the
exact 4-delivery schedule (1 + 3 retries).

## C. Changes

| # | Change | Where |
|---|---|---|
| 1 | `AuthServiceTest` — rotation+hash-only refresh storage, enumeration-safe login/forgot, reset kills sessions, idempotent logout, register event+OTP | farm-kart-app-services (+ starter-test dep) |
| 2 | `OrderPaymentStatusConsumerTest` — monotonic saga idempotency incl. PAID-never-downgraded, REFUNDED-untouchable | farm-kart-app-services |
| 3 | `AuthControllerContractTest` — standalone MockMvc + `GlobalExceptionHandler`; pins envelope/status/validation | farm-kart-app-rest |
| 4 | `KafkaDeadLetterRoutingTest` — embedded broker, real error-handler bean | starter-common (+ spring-kafka-test dep) |
| 5 | DLT suffix pinned to `.DLT` (bug fix) | `FkKafkaAutoConfiguration` |
| 6 | e2e smoke script | `scripts/e2e-smoke.sh` |
| 7 | k6 performance journey + thresholds | `infra/perf/` |
| 8 | TESTING.md, ADR-0011, this record, README pointer | docs |

## D. Deliberate non-changes

- **Coverage gate stays advisory** (80%, `haltOnFailure=false`): hard-failing
  a low-coverage codebase forces test theater; Sonar tracks the ratchet.
- **No Spring-Cloud-Contract/Pact**: one internal consumer pair (agent →
  farm-kart-app) doesn't justify a broker-of-contracts; the standalone
  contract tests + ArchUnit prefix rule cover today's surface.
- **No Maven-run e2e/perf**: they need the full stack; Phase 11's compose
  environment wires `e2e-smoke.sh` and k6 into CI.
- **notification/agent service unit tests** limited to what Phases 7–9 added:
  their remaining logic is thin Kafka/HTTP plumbing already covered by
  platform tests; revisit as logic accumulates.

## E. Verification

- `./mvnw clean install`: BUILD SUCCESS (all modules).
- New tests: 10 + 6 + 5 + 1 = 22, all green; total green suite incl.
  ArchUnit 11/11. Embedded-Kafka test ~11s.
- `bash -n scripts/e2e-smoke.sh` clean; script and k6 journey await a running
  stack (Phase 11 wires them into CI).
- Standing watch item unchanged: first CI run of the Testcontainers suites.
