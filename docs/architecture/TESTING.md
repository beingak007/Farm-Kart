# FARMKART — Testing Reference

> Phase 10 — 2026-12-22. What kind of test goes where, how to run them, and
> the conventions new code follows. Decision record: ADR-0011.

## 1. The layers

| Layer | Lives in | Needs | Examples |
|---|---|---|---|
| Unit | same module, `src/test/java`, `*Test` | nothing | `AuthServiceTest`, `OrderPaymentStatusConsumerTest`, `OutboxMetricsTest` |
| API contract | `*-rest` module, standalone MockMvc | nothing | `AuthControllerContractTest` |
| Kafka integration | starter-common, `@EmbeddedKafka` | nothing (in-JVM broker) | `KafkaDeadLetterRoutingTest` |
| Architecture | `architecture-tests` (11 ArchUnit rules) | nothing | layering, outbox-only publishing, `/api/v1` controllers, HTTP timeouts |
| DB migration / outbox | `db-migration-tests` (Testcontainers) | **Docker** | `MySqlContextMigrationTest`, `PostgresMigrationTest`, `OutboxFlowTest`, `MigrationNamingConventionTest` |
| e2e smoke | `scripts/e2e-smoke.sh` | a running stack | edge routing, auth round trip, RBAC, revocation |
| Performance | `infra/perf/*.js` (k6) | a running stack + k6 | login + browse journey with SLO thresholds |

## 2. Running them

```bash
./mvnw test                 # unit + contract + embedded-kafka + ArchUnit
./mvnw verify               # + Failsafe (*IT), JaCoCo report, quality profile in CI
./mvnw -pl db-migration-tests test   # Testcontainers suites (needs Docker; auto-skip without)
./scripts/e2e-smoke.sh               # against a live stack
k6 run infra/perf/k6-login-and-browse.js
```

CI (`test.yml`) runs `mvn verify` on every PR — the runner has Docker, so the
Testcontainers suites execute there even when local machines skip them.

## 3. Conventions

1. **Every bug fix and significant change ships a test in the same change**
   (transformation brief, critical rules). Put it in the lowest layer that can
   catch the regression.
2. Unit tests mock only module boundaries (repositories, gateways, clocks) —
   never the class under test; prefer real domain objects over mocks of them.
3. Contract tests pin what external clients see — status codes, the
   `ApiResponse` envelope, validation behavior. Changing one is a breaking API
   change and needs a migration strategy first.
4. Kafka behavior is tested against a real broker (embedded or container),
   never against mocked templates: the DLT suffix bug (ADR-0011 §Consequences)
   is exactly the class of defect mocks cannot catch.
5. Testcontainers classes declare `@Testcontainers(disabledWithoutDocker =
   true)` so a Docker-less machine skips instead of fails.
6. Naming: `*Test` = Surefire (fast, every build); `*IT` = Failsafe (reserved
   for suites that need the verify phase).
7. Coverage: JaCoCo runs in `verify` with an 80% advisory threshold
   (`haltOnFailure=false`), fed to SonarCloud. The gate is deliberately
   advisory while coverage is being built up; modules that reach 80% should
   not sink back (ratchet by review, flip to hard-fail per module when stable).

## 4. What is deliberately not here

- **No mock-heavy controller @SpringBootTest slices**: standalone MockMvc gives
  the same contract signal in milliseconds without a context.
- **No e2e suite in Maven**: an e2e needs the full stack (5 services + MySQL +
  PG + Redis + Kafka + Eureka); that belongs to the compose/K8s environment
  (Phase 11), with `e2e-smoke.sh` as its executable spec.
- **No synthetic coverage chasing**: DTOs, config holders and generated
  OpenAPI metadata are excluded from coverage in the parent pom.
