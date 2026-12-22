# FARMKART — Architecture Gap Analysis

> Phase 1 audit — 2026-12-22. Gaps between the as-built system
> (`CURRENT_ARCHITECTURE.md`) and the target capabilities (independent deployment &
> scaling, HA, DDD, hexagonal architecture, EDA, database-per-service, PG+MySQL,
> automated migrations, CI/CD, observability, security, API evolution, horizontal
> scaling, automated testing). Each gap carries severity and evidence. **No changes
> were made during this audit.**

Severity: 🟥 critical (blocks a stated objective) · 🟧 major (significant risk/effort) ·
🟨 moderate · 🟩 minor / hygiene.

---

## G-01 🟥 Testing is absent — the single biggest risk to any refactoring

**Evidence**: one test file in the whole reactor (`RedisTokenRevocationServiceTest`);
no Testcontainers dependency anywhere; `test.yml` runs `mvn verify -P quality` but there
is nothing to run; JaCoCo threshold 0.80 is configured with `haltOnFailure=false`
(`microservices_platform/pom.xml`), so the gate never fails; SonarCloud coverage gate is
skipped when `SONAR_TOKEN` is absent.

**Impact**: every later phase (module extraction, DB changes, security hardening)
depends on a safety net that does not exist. The elaborate CI pipeline currently gives
false confidence — it verifies compilation and static analysis, not behaviour.

**Direction**: characterization tests for auth/order/payment flows first, Testcontainers
(MySQL + PostgreSQL + Kafka + Redis) integration tests per deployable, migration tests,
then flip JaCoCo to enforce an honest (initially low) threshold that ratchets up.

## G-02 🟥 Independent deployment & scaling (objectives 1, 2, 14) do not exist for domains

**Evidence**: nine domain modules + framework are compiled into one deployable
(`FarmKartAppConfig` component-scans them; `farm-kart-app-rest/pom.xml` depends on nine
`-rest` modules). Only notification and agent are independent.

**Impact**: a change to market-price redeploys orders and payments; farmer-season read
spikes force scaling the whole monolith; one bad domain (e.g. an ES outage in catalog
search) shares a JVM, thread pools and connection pools with payments.

**Direction**: this is *not automatically wrong* — the modular monolith has clean
internal boundaries (no cross-domain imports, no cross-domain FKs) and is cheap to
operate. The gap is the *absence of an extraction path*: no per-domain deployability,
and the deployment model (one compose host per env, see G-10) cannot scale replicas.
Target design (Phase 2) should treat farm-kart-app as a well-factored monolith from
which services are extracted **by measured need** (candidates: product-catalog+search,
order/payment, warehouse+logistics), not wholesale.

## G-03 🟥 High availability (objective 3): every tier is a single point of failure

**Evidence**: `docker/deploy/docker-compose.yml` — one host per environment, one
container per service, `restart: unless-stopped`; single Eureka, single gateway, single
MySQL/PostgreSQL/Redis/ES/Kafka (KRaft single node); no replicas, no load balancer, no
resource limits.

**Impact**: host loss = full outage; deploys are `docker compose up -d`
(stop-the-world per container), despite health-verified rollback.

**Direction**: Phase 11 decision — either multi-node compose/Swarm with replicated
stateless tiers + managed databases, or Kubernetes (k8s manifests already exist for
Kafka UI, so the team has some familiarity). Do not introduce k8s before the monolith
split strategy is decided; a replicated monolith behind a real LB is a legitimate
intermediate step.

## G-04 🟧 Database-per-service (objective 7): one MySQL schema shared by ten domains

**Evidence**: single `farmkart` MySQL database migrated by one Flyway bean with ten
locations (`FarmKartAppConfig.farmKartFlyway`); one shared `flyway_schema_history`.

**Mitigating reality**: migration SQL shows **no cross-domain foreign keys**, and
JPA repositories/entities are cleanly per-domain — logical ownership is already in place.
notification, agent, framework (PG) and warehouse-app (PG) already own separate databases.

**Impact**: domains cannot be extracted without a data split; one `flyway_schema_history`
couples all domain migrations into one ordered stream (epoch versions + `outOfOrder`
mitigate ordering but not coupling); a runaway query in one domain starves others
(shared Hikari pool, max 10/20).

**Direction**: interim step with near-zero risk — separate Flyway beans (or separate
schemas) per domain within the same MySQL instance, giving each domain its own history
table; full physical separation only when a domain is extracted.

## G-05 🟧 Event-driven communication (objective 6): no outbox, duplicated idempotency, no DLQ/versioning

**Evidence**: `OrderService`/`PaymentService` publish Kafka events inside
`@Transactional` methods — dual-write (commit-then-lost-publish, or publish-then-rollback
ghost events). `DurableEventGuard` is copy-pasted in notification-services and
admin-services; the starter-common `EventProcessingGuard` is in-memory, dev-only. No
dead-letter topics, no consumer retry policy, no event schema versioning (plain JSON,
`FkBaseEvent` has `eventId` but no version field was found), no correlation-id
propagation into Kafka records.

**Direction**: transactional outbox in the publishing services (table + poller or Debezium
later); promote `DurableEventGuard` into a shared starter with pluggable persistence;
`DefaultErrorHandler` + DLT per consumer; add `version` + `correlationId` to `FkBaseEvent`.

## G-06 🟧 Hexagonal/internal structure (objectives 4, 5): layered, not ports-and-adapters — and no enforcement

**Evidence**: uniform `client → repository → services → rest` layering. Services depend
directly on JPA entities and repositories (e.g. `CropCatalogService` imports entities);
controllers sometimes use entities directly (`CropController` imports `CropCategory`);
no domain layer separate from persistence; no ArchUnit or enforced package rules —
discipline is by convention only (currently respected: zero cross-domain imports found).

**Impact**: moderate — the 4-module split already enforces direction at the Maven level.
The real gap is (a) entities leaking into REST/service contracts and (b) nothing failing
the build when someone adds the first cross-domain import.

**Direction**: ArchUnit test module wired into `test.yml` (cheap, high value, zero
runtime risk) before any repackaging; full hexagonal restructuring only for services
being extracted — do not rewrite stable modules for style.

## G-07 🟧 Security (objective 12) gaps at the edge and in shared coupling

**Evidence**:
- Gateway: no authentication, CORS `allowedOrigins: "*"` with all methods/headers,
  `discovery.locator.enabled: true` auto-routes *any* Eureka-registered service id.
- `FkApiRoleRegistry`: authorization rules for all domains hard-coded in starter-common —
  a business-authorization change requires rebuilding every service; rules are
  path-prefix based (`/api/v1/orders/` …), so a new controller path silently falls through
  to the registry's default behaviour.
- `JwtAuthenticationFilter` swallows parse exceptions (`catch (Exception ignored)`) and
  continues as anonymous — correct for optional auth, but means token errors are
  invisible (no metric/log).
- Dev JWT secret fallback present in `application.yml` (prod profile correctly requires
  `${JWT_SECRET}`); no service-to-service authentication (agent → farm-kart-app is
  plain HTTP with the user's bearer token or none); no rate limiting at the gateway;
  no secrets manager (plain `.env` on deploy hosts).

**Direction**: disable the discovery locator; restrict CORS to known origins; move
JWT verification (or at least coarse route guarding + rate limiting) to the gateway;
per-service ownership of authorization rules; introduce internal service credentials
(client-credentials or mTLS) when the first extraction happens.

## G-08 🟧 Observability (objective 11): health checks only

**Evidence**: actuator `health,info` only; no Micrometer registry (Prometheus),
no OpenTelemetry/tracing, no JSON logging, no logback config at all, no dashboards.
`X-Request-Id` exists for HTTP ingress but does not propagate into Kafka or the agent's
outbound HTTP calls.

**Impact**: once the monolith is split or replicated, debugging without traces,
correlated logs or metrics becomes guesswork. Also blocks measured scaling decisions
(G-02 "extract by need" requires numbers).

**Direction**: Micrometer + Prometheus endpoint (`management.endpoints` + one
dependency), OTel Java agent or Micrometer Tracing with W3C propagation (HTTP + Kafka),
structured logging via logstash-logback-encoder with `requestId`/`traceId` in MDC —
all additive, low risk, and a prerequisite for Phase 2's scaling claims.

## G-09 🟨 Resilience (objective 3): no circuit breakers, retries or explicit timeouts

**Evidence**: no resilience4j (or any equivalent) anywhere; agent's tool executors call
farm-kart-app over HTTP with no visible timeout/retry policy; Kafka consumers have no
error handler configuration.

**Direction**: Resilience4j (already the stated preference) on agent→app clients and on
gateway routes; explicit connect/read timeouts everywhere; sensible Kafka
`DefaultErrorHandler` with backoff — contained, incremental changes.

## G-10 🟨 PostgreSQL + MySQL strategy (objective 8) is accidental, not designed

**Evidence**: MySQL for core/domains/notification/agent; PostgreSQL for framework and
warehouse-app; Flyway migrations are written per-engine with no `postgresql/`/`mysql/`
split (each DB has exactly one engine today); `validateOnMigrate=false` and
`outOfOrder=true` platform-wide weaken drift detection; one dormant Cassandra CQL file
and an unused ES tracker SQL suggest aspirational tech.

**Impact**: current state works; the stated objective (any service runnable on either
engine) is **not met and may not be worth meeting globally**. Dual-engine support costs
double migration testing per service.

**Direction (Phase 5 decision)**: pick *per service* whether dual-engine is a real
requirement (e.g. productized deployments) or whether "one service, one engine, chosen
deliberately" suffices. If dual-engine is confirmed: vendor-split Flyway locations
(`db/migration/{service}/{vendor}/`), Testcontainers matrix, and documented SQL
compatibility rules. Either way: turn `validateOnMigrate` on and document the
`outOfOrder` policy.

## G-11 🟨 API evolution (objective 13) partially covered

**Evidence**: all endpoints under `/api/v1/` (good); shared `ApiResponse` envelope and
error codes (good); springdoc per service (good). But: no contract tests, no recorded
OpenAPI artifacts in CI, UI/MCP clients consume hand-written clients, and DTOs live in
`-client` modules whose breaking changes are only caught at compile time *inside* the
monorepo (fine today, insufficient after extraction).

**Direction**: publish OpenAPI specs as build artifacts + diff check in CI now;
consumer-driven contracts (Spring Cloud Contract or Pact) when the first service is
extracted.

## G-12 🟨 Shared-library shape: starter-common is drifting toward a god-module

**Evidence**: starter-common mixes true platform infrastructure (Kafka/Redis/JWT/Flyway
config) with **business-owned content**: all 14 domain event contracts, `FkTopics`,
`FkApiRoleRegistry` (authorization business rules), `UserRoleEnum`, currency constants,
SMS gateway, geo math. `DurableEventGuard` is duplicated in two services instead of
being shared. See `DEPENDENCY_ANALYSIS.md` §4.

**Impact**: any event or role change rebuilds and redeploys everything; the registry
inverts ownership (platform lib knows every domain's endpoints).

**Direction**: split into `platform-starter` (infra), `platform-events-api`
(base event type + publisher SPI), and per-domain event contract modules (or a single
`contracts` module as an interim step); move role rules toward their services.

## G-13 🟩 Documentation / repo hygiene drift

- `docs/CICD.md`: "3 deployables", "Spring Boot 3.3" — now 5 deployables, Boot 3.5.16.
- Dormant Cassandra migration in product-catalog and `ELASTICSEARCH_INDEX_TRACKER.sql`
  with no runtime counterpart — either wire them or remove them.
- `elasticsearch-manager` is not in the Maven reactor; ES index application is manual.
- `PDF/` directory at repo root (unclear purpose); `.idea/` committed in two places.
- No ADRs (`docs/architecture/architecture-decisions/` starts with this audit).

---

## Scorecard vs the 15 stated objectives

| # | Objective | Status |
|---|---|---|
| 1 | Independent microservice deployment | 🟥 only 2 of ~11 domains independent |
| 2 | Independent service scaling | 🟥 blocked by G-02 + G-03 |
| 3 | High availability & fault tolerance | 🟥 single hosts, no resilience layer |
| 4 | Domain-driven design | 🟧 boundaries exist & are respected; no enforcement, no ubiquitous domain layer |
| 5 | Clean / hexagonal architecture | 🟧 consistent layering; entities leak upward; no ArchUnit |
| 6 | Event-driven communication | 🟧 real Kafka EDA exists; no outbox/DLQ/versioning |
| 7 | Database-per-service | 🟧 4 DBs exist; 10 domains share one MySQL schema (clean table ownership) |
| 8 | PostgreSQL & MySQL compatibility | 🟨 both engines in use; no compatibility strategy |
| 9 | Automated database migrations | 🟩 Flyway everywhere, good conventions; validate off |
| 10 | CI/CD & DevOps automation | 🟩 strong pipeline; deploy target is the weak link |
| 11 | Centralized observability | 🟥 health checks only |
| 12 | Security & access control | 🟧 solid JWT/OTP/revocation core; open edge, coupled authz |
| 13 | Backward-compatible API evolution | 🟨 v1 paths + envelope; no contract safety net |
| 14 | Horizontal scaling | 🟥 nothing prevents it in code (stateless JWT), everything in deployment does |
| 15 | Automated testing | 🟥 one test |
