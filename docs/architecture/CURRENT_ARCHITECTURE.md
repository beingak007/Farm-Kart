# FARMKART — Current Architecture (As-Built Audit)

> Phase 1 audit snapshot — 2026-12-22. Describes what exists in the repository today,
> verified against source, configuration and build files. No recommendations here;
> see `ARCHITECTURE_GAP_ANALYSIS.md` for gaps and `SCALABILITY_ANALYSIS.md` for bottlenecks.

---

## 1. System context

FARMKART is an agri-commerce platform connecting farmers, buyers, logistics and
warehousing, with market-price data, AI advisory and an LLM agent. The repository is a
monorepo:

| Area | Path | Technology |
|---|---|---|
| Backend platform (Maven reactor) | `microservices_platform/` | Java 21, Spring Boot 3.5.16, Spring Cloud 2025.0.3 |
| Web frontend | `farm-kart-ui/` | React + Vite, TanStack Query, MSAL (Microsoft), Google sign-in |
| MCP server | `farm-kart-mcp/` | TypeScript (tools + clients over the platform APIs) |
| Infrastructure | `docker/`, `infra/`, `docker-compose.yml` | Docker Compose; Kafka stack (KRaft) + Kafka UI; k8s manifests for Kafka UI only |
| CI/CD | `.github/workflows/` (15 workflows) | GitHub Actions → GHCR → SSH + docker compose deploys |
| Tooling / docs | `scripts/`, `docs/`, `MIGRATION.md`, `README.md` | migration scaffolding, branch protection, CI docs |

## 2. Deployment topology — the single most important fact

**The platform is a modular monolith plus four satellites, not 18 microservices.**
Only five Spring Boot applications exist (verified: `@SpringBootApplication` classes and
`spring-boot-maven-plugin` repackaging):

| Deployable | Port | Context path | Role |
|---|---|---|---|
| `farm-kart-app` | 8080 | `/farm-kart` | **Merged application**: core (auth, users, orders, payments, products, vendors, sheet uploads) **plus** farmer, buyer, logistics, warehouse, market-price, admin, product-catalog, reporting, ai-advisory and the framework engine — all compiled in as libraries |
| `notification` | 8087 | `/notification-service` | Separate service; Kafka consumer of domain events; SMS/push templates |
| `agent` | 8091 | `/agent-service` | Separate service; LLM agent (OpenAI) calling farm-kart-app over HTTP tool executors |
| `api-gateway` | 8079 | — | Spring Cloud Gateway; routes `/farm-kart/**`, `/notification-service/**`, `/agent-service/**` via Eureka (`lb://`), discovery-locator auto-routing enabled |
| `discovery-service` | 8084 | — | Eureka server |

The merge is implemented in
`farm-kart-app/farm-kart-app-rest/.../FarmKartAppConfig.java`:
`@ComponentScan` / `@EntityScan` / `@EnableJpaRepositories` over the nine domain
packages, and `farm-kart-app-rest/pom.xml` depends on the nine domain `-rest` modules
plus `framework-repository`. Agent's config confirms it:
*"All domain APIs now live in the single Farm Kart app (port 8080)"* and every
`farmkart.services.*-url` points to the same `FARMKART_APP_URL`.

Every deployable registers with Eureka (toggle `EUREKA_ENABLED`; local no-Eureka mode
via `GATEWAY_STATIC=1` / `static-routing` profile).

## 3. Module inventory

Reactor root `microservices_platform/pom.xml` (`com.farmkart:farm-kart-parent`,
`0.0.1-SNAPSHOT`) with 17 top-level modules. Domain modules follow a uniform 4-layer
split:

```
{domain}/
├── {domain}-client      → DTOs, enums, constants          (depends: starter-common)
├── {domain}-repository  → JPA entities + repositories     (depends: {domain}-client)
├── {domain}-services    → business services               (depends: {domain}-repository, starter-common)
└── {domain}-rest        → controllers                     (depends: {domain}-services, common-rest)
```

| Module | Kind | Notes |
|---|---|---|
| `starter-common` | Shared library (auto-configuration) | DTO envelope (`ApiResponse`/`ApiError`), enums, **all domain event records + `FkTopics`**, `DomainEventPublisher`, Kafka auto-config, Redis cache config, JWT token service + Redis token revocation, `FkApiRoleRegistry` (path→role table), Flyway defaults, SMS gateway, geo util |
| `common-rest` | Shared library (auto-configuration) | Security filter chain (`FkSecurityAutoConfiguration`, `JwtAuthenticationFilter`, `FkRoleAuthorizationManager`), global exception handler, response advice, `RequestIdFilter` (X-Request-Id → MDC) |
| `framework` | Library (no `-rest`) | Metadata-driven model/view/grid engine (`fk_models`, `fk_views`, `fk_view_fields`) on **PostgreSQL**; exposed inside farm-kart-app at `/api/v1/framework` |
| `farm-kart-app` | **Deployable** | Core domain + aggregation point for all domain modules |
| `farmer`, `buyer`, `logistics`, `warehouse`, `market-price`, `admin`, `product-catalog`, `reporting`, `ai-advisory` | Domain libraries | Compiled into farm-kart-app; no own `Application` class; warehouse additionally owns a PostgreSQL "warehouse-app" datasource |
| `notification`, `agent` | **Deployables** | Own DBs, own Flyway, own Dockerfiles |
| `api-gateway`, `discovery-service` | **Deployables** | Spring Cloud Gateway / Eureka |
| `elasticsearch-manager` | **Not a Maven module** | Resource folder: ES index mapping JSON (`farmkart_crops`) + `ELASTICSEARCH_INDEX_TRACKER.sql` |

REST surface: 22 controllers, all under versioned paths `/api/v1/...` (auth, farmers,
buyers, vendors, orders, payments, products, catalog, shipments, warehouses (3),
market-prices, notifications (2), admin/audit-logs, reports, ai-advisory, agent,
framework, sheets, currencies).

## 4. Data architecture

| Database | Engine | Owner | Migration mechanism |
|---|---|---|---|
| `farmkart` | MySQL 8 | farm-kart-app **and all nine merged domains** | **One programmatic Flyway bean** (`farmKartFlyway` in `FarmKartAppConfig`) running 10 classpath locations: `db/migration/{core,farmer,buyer,logistics,warehouse,market_price,admin,product_catalog,reporting,ai_advisory}`; Boot's Flyway auto-config disabled (`spring.flyway.enabled: false`) |
| `farmkart_framework` | PostgreSQL 16 | framework module | Own Flyway via `FrameworkDataSourceConfig` (`db/migration/framework`) |
| `farmkart_warehouse_app` | PostgreSQL 16 | warehouse module (app side) | Own Flyway via `WarehouseAppDataSourceConfig` (`db/migration/warehouse_app`) |
| `farmkart_notification` | MySQL 8 | notification service | Boot Flyway, `db/migration/notification` (incl. `processed_events`) |
| `farmkart_agent` | MySQL 8 | agent service | Boot Flyway, `db/migration/agent` |
| Elasticsearch 8.15 | — | product-catalog (crop search), index `farmkart_crops` | Mapping JSON in `elasticsearch-manager`; applied out-of-band |
| Redis 7 | — | shared: cache (`FkCacheNames`), OTP state, JWT revocation list | n/a |
| Cassandra | — | **dormant** — one CQL file in `product-catalog-rest/.../cassandra/migration/`, but no Cassandra runtime config and none in docker-compose | n/a |

Conventions (consistent and real): epoch-second Flyway versions
(`V1719504200__FARM-010.sql`), per-domain location directories, `scripts/create-migration.sh`
scaffolding, `ddl-auto: validate` everywhere (Hibernate never generates schema).
Shared Flyway settings (`FlywayMigrationDefaults`): `baselineOnMigrate=true`,
`outOfOrder=true`, `validateOnMigrate=false`.

**Data ownership discipline inside the shared MySQL DB is good**: a scan of all
migration SQL found no foreign keys crossing domain boundaries (core references its own
`users`/`orders`/`categories`; warehouse → `warehouses`; product_catalog →
`crop_categories`; framework → its own tables). Domains share the *database* but not
each other's *tables*.

farm-kart-app runs **three datasources / EntityManagerFactories / transaction managers**
in one JVM: primary MySQL, framework PostgreSQL, warehouse-app PostgreSQL.

## 5. Messaging (Kafka)

- Kafka (KRaft single node) + Provectus UI via `infra/kafka/`; topics initialised by
  `init-topics.sh`.
- **Contracts**: all event records (`OrderCreatedEvent`, `PaymentSuccessEvent`,
  `FarmerCreatedEvent`, `ShipmentDeliveredEvent`, `WarehouseBookedEvent`, … 14 total)
  plus `FkTopics` live in `starter-common`; JSON (de)serialization with
  `spring.json.trusted.packages: com.farmkart.*`.
- **Publishers** (via `DomainEventPublisher`): auth, order, payment and sheet-upload in
  core; farmer, buyer, logistics (shipments), warehouse (bookings + live location),
  market-price, product-catalog, notification.
- **Consumers**:
  - notification: `DomainNotificationConsumer` (8 domain topics) + `NotificationService`
    (`NOTIFICATION_TRIGGERED`);
  - admin (inside the monolith): `PlatformAuditConsumer` (9 topics → audit log).
- **Idempotency**: both consumers deduplicate by `eventId` via `DurableEventGuard`
  backed by `processed_events` tables — **but the class is copy-pasted in
  notification-services and admin-services**. An in-memory `EventProcessingGuard` in
  starter-common is explicitly documented as dev-only and is not used by the durable
  consumers.
- Events are published from inside `@Transactional` methods (e.g. `OrderService`,
  `PaymentService`) — **no transactional outbox**; no DLQ, no retry topics, no schema
  registry / explicit event versioning.

## 6. Security

- **Authentication**: stateless JWT (jjwt 0.13), access 15 min / refresh 7 days
  (refresh tokens persisted in `refresh_token` table), BCrypt passwords, OTP login with
  Redis-backed rate limits (send 3/15 min, verify 5, lock 15 min), Google/Microsoft
  OAuth client-id support, SMS via pluggable gateway (console/Fast2SMS).
- **Authorization**: shared servlet filter chain in `common-rest`
  (`FkSecurityAutoConfiguration`, toggle `farmkart.security.enabled`); every request is
  decided by `FkRoleAuthorizationManager` against the **static path→role table
  `FkApiRoleRegistry` in starter-common** (MASTER_ADMIN always allowed; `/api/v1/auth/`,
  `/api/v1/currencies` public; actuator/swagger permitted).
- **Revocation**: Redis-backed JWT revocation (`RedisTokenRevocationService`) with
  logout endpoint (recent work); filter checks revocation on every request.
- **Gateway**: pure pass-through — no authentication at the edge; global CORS
  `allowedOrigins: "*"`; `discovery.locator.enabled: true` auto-exposes any registered
  service id as a route.
- **Secrets**: env-var driven; dev fallback JWT secret
  (`change-me-in-production-...`) in `application.yml`; prod profile requires
  `${JWT_SECRET}` with no default. CI runs Gitleaks, CodeQL, OWASP dependency check
  (fail ≥ CVSS 7), dependency review with license denylist.

## 7. Observability

- Actuator limited to `health,info` (+ liveness/readiness probes) on every service;
  gateway additionally exposes the `gateway` endpoint.
- `RequestIdFilter` assigns/propagates `X-Request-Id` into MDC and response headers
  (HTTP in only — no evidence of propagation into Kafka records or agent→app HTTP calls).
- **No** metrics export (no Prometheus/Micrometer registry config), **no** tracing
  (no OpenTelemetry/Brave), **no** structured JSON logging (no logback configuration
  files at all — Boot defaults), **no** Grafana dashboards. The only monitoring UI in
  the repo is Kafka UI.

## 8. Build & quality gates

- Parent POM manages all internal artifacts in `dependencyManagement`, imports Spring
  Cloud + AWS SDK BOMs, pins jjwt/springdoc/swagger versions.
- Quality plugins configured: JaCoCo (0.80 instruction threshold, **`haltOnFailure=false`**),
  Checkstyle (fails on warning), PMD, SpotBugs (Max/Medium), OWASP, SonarCloud
  (project `beingakstyle_farm-kart-microservice`).
- **Tests: effectively none** — one unit test in the whole reactor
  (`RedisTokenRevocationServiceTest` in starter-common). No Testcontainers, no
  integration tests, no contract tests, no ArchUnit.

## 9. CI/CD & environments

Well-developed GitHub Actions pipeline (see `docs/CICD.md`): PR orchestrator
(`pr-checks.yml`) fans out to build / test+static-analysis / security (Gitleaks,
CodeQL, dependency review) / OWASP / Sonar / Docker build, aggregates one required
`Quality Gate` status; develop→dev and main→stage auto-deploys, manual QA, prod behind
typed confirmation + required reviewers; rollback workflow; weekly security scan;
failure fan-out to email/Slack/Teams.

Deployment model: GHCR images (`sha-<commit>` tags), SSH to one host per environment,
`docker compose pull && up -d`, health verification, auto-rollback on failure
(`docker/deploy/docker-compose.yml` template; runtime config from `/opt/farmkart/.env`).

Known documentation drift: `docs/CICD.md` says "3 deployables" and "Spring Boot 3.3"
(now 5 deployables on Boot 3.5.16); `README.md`/`MIGRATION.md` were updated 2026-12-22
when the unused complex-migration-tracker was removed.

## 10. Frontend & MCP

- `farm-kart-ui`: React + Vite SPA; API client layer (`src/api/client.js`,
  `farmkart.js`), TanStack Query (`src/queries`), auth context with MSAL +
  remember-username, pages for login, catalog, farm and cart; dev server 5173.
- `farm-kart-mcp`: TypeScript MCP server (`src/tools`, `src/clients`) exposing platform
  operations to LLM clients.

## 11. Local & dev runtime

- `docker-compose.yml`: MySQL 8, PostgreSQL 16 (framework + warehouse-app init),
  Redis 7, Elasticsearch 8.15, farm-kart-app container.
- `dev-local-startup.sh`: builds reactor, starts the five deployables in `screen`
  sessions (+ optional Kafka stack + UI dev server); `prod-local-startup.sh` variant.
- Sheet uploads: local dir default (`./uploads/sheets`) with S3 columns added by a
  later migration (FARM-025) and AWS SDK v2 S3 presign support (7-day dev / 1-day prod
  expiry) — storage appears mid-migration from local disk to S3.
