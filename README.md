# Farm Kart — Farmer Digital Farm Kart App Platform

[![CI](https://github.com/beingakstyle/farm-kart-microservice/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/beingakstyle/farm-kart-microservice/actions/workflows/ci.yml)
[![Quality Gate Status](https://sonarcloud.io/api/project_badges/measure?project=beingakstyle_farm-kart-microservice&metric=alert_status)](https://sonarcloud.io/project/overview?id=beingakstyle_farm-kart-microservice)
[![Coverage](https://sonarcloud.io/api/project_badges/measure?project=beingakstyle_farm-kart-microservice&metric=coverage)](https://sonarcloud.io/project/overview?id=beingakstyle_farm-kart-microservice)
[![Bugs](https://sonarcloud.io/api/project_badges/measure?project=beingakstyle_farm-kart-microservice&metric=bugs)](https://sonarcloud.io/project/overview?id=beingakstyle_farm-kart-microservice)
[![Vulnerabilities](https://sonarcloud.io/api/project_badges/measure?project=beingakstyle_farm-kart-microservice&metric=vulnerabilities)](https://sonarcloud.io/project/overview?id=beingakstyle_farm-kart-microservice)
[![Security Rating](https://sonarcloud.io/api/project_badges/measure?project=beingakstyle_farm-kart-microservice&metric=security_rating)](https://sonarcloud.io/project/overview?id=beingakstyle_farm-kart-microservice)
[![Java Version](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)](https://openjdk.org/projects/jdk/21/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5.16-6DB33F?logo=spring-boot&logoColor=white)](https://spring.io/projects/spring-boot)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](LICENSE)
[![PRs Welcome](https://img.shields.io/badge/PRs-welcome-brightgreen.svg)](CONTRIBUTING.md)

A production-ready modular-monolith platform (Java 21 + Spring Boot 3.5.16) connecting farmers directly with buyers, logistics partners, warehouses, and financial institutions.

**Architecture (2026-07):** the platform runs as **3 deployables** instead of 12. All domain modules (farm-kart-app, farmer, buyer, logistics, warehouse, market-price, admin, product-catalog, reporting, ai-advisory) are merged into the single **Farm Kart app** on port 8080. Only two real microservices remain separate: **Notification** (async Kafka consumer + external SMS/Email/Push providers, port 8087) and **Agent** (LLM/OpenAI workload, port 8091). Domain code still lives in its own Maven modules (`-client`/`-repository`/`-service`/`-rest`), so module boundaries and ownership stay intact — only the deployment units were consolidated to cut maintenance overhead.

---

## Platform Engineering (API + Events)

Recent senior-architecture changes applied across all microservices. Source modules are listed so you know **where** each piece lives.

### Standard API envelope (no internal errors exposed)

All REST services return the same JSON contract. Internal stack traces, SQL, and provider errors never reach the client.

| Component | Module / path |
|---|---|
| `ApiResponse`, `ApiError`, `ApiErrorCode`, `FieldErrorDetail`, `ResponseMeta` | `starter-common/.../dto/` |
| `BusinessException` (safe user-facing messages + error codes) | `starter-common/.../exception/` |
| `RequestContext` (correlation ID via MDC) | `starter-common/.../context/` |
| `RequestIdFilter` (`X-Request-Id` on every request/response) | `common-rest/.../filter/` |
| `GlobalExceptionHandler` (validation, 404, 409, 500 — safe messages only) | `common-rest/.../exception/` |
| `ApiResponseBodyAdvice` (adds `meta.requestId` + `meta.timestamp` on success) | `common-rest/.../advice/` |
| UI client — `ApiClientError`, `parseApiResponse()` | `farm-kart-ui/src/api/errors.js`, `client.js` |
| MCP client — `FarmKartApiError`, typed `unwrap()` | `farm-kart-mcp/src/clients/api.ts`, `types/index.ts` |

**Success response example:**

```json
{
  "success": true,
  "data": { "id": 101 },
  "meta": { "requestId": "uuid", "timestamp": "2026-06-30T10:00:00Z" }
}
```

**Error response example (UI-safe):**

```json
{
  "success": false,
  "message": "Farmer not found for userId: 42",
  "error": { "code": "RESOURCE_NOT_FOUND", "message": "Farmer not found for userId: 42" },
  "meta": { "requestId": "uuid", "timestamp": "2026-06-30T10:00:00Z" }
}
```

**Validation errors** include `error.details[]` with `{ "field", "message", "code" }` for form-level UI display.

---

### Event-driven architecture (Kafka)

Events publish through a **transactional outbox** (`event_outbox` table, written in the
business transaction; a relay delivers to Kafka) — no ghost events, no lost events.
Delivery is **at-least-once**: consumers stay idempotent. Failed consumer deliveries
retry with exponential backoff, then park on `<topic>.DLT`. Every record carries
`fk-event-version` and (when a request started it) `fk-correlation-id` headers.
Full reference: `docs/architecture/EVENT_COMMUNICATION.md`.

| Component | Module / path |
|---|---|
| `FkTopics` (live/reserved), `FkBaseEvent`, `FkEventHeaders`, event records | `farm-kart-contracts/.../contracts/events/` |
| `DomainEventPublisher` (outbox mode, or after-commit direct mode) | `starter-common/.../events/` |
| `OutboxEventWriter` / `OutboxRelay` / `FkOutboxAutoConfiguration` | `starter-common/.../outbox/` |
| `DurableEventGuard` + `ProcessedEventStore` (idempotent consumers) | `starter-common/.../events/` |
| `FkKafkaAutoConfiguration` (publisher, retry + DLT error handler) | `starter-common/.../configuration/` |
| `FkKafkaConsumerConfiguration` (`@EnableKafka`) | `starter-common/.../events/` |
| `PlatformAuditConsumer` (writes audit logs from domain events) | `admin/.../service/` |
| `DomainNotificationConsumer` (welcome, order, payment, delivery alerts) | `notification/.../service/` |
| `OrderPaymentStatusConsumer` (order↔payment saga step, ADR-0006) | `farm-kart-app/.../service/order/` |
| `DurableEventGuard` + `processed_domain_events` table (idempotency) | `admin`, `notification` |

**Event flow example (farmer onboard):**

```
POST /farm-kart-app/api/v1/farmers/onboard
  → DB save
  → Kafka: farmkart.farmer.created
  → Admin module (same app): audit log
  → Notification service: welcome PUSH/SMS
```

**Producers (who publishes what):**

| Producer | Topics published |
|---|---|
| Farm Kart App (8080) — Farm Kart App domain | `user.registered`, `order.created`, `order.cancelled`, `payment.success`, `payment.failed`, `sheet.uploaded` |
| Farm Kart App (8080) — Farmer domain | `farmer.created`, `farmer.verified` |
| Farm Kart App (8080) — Buyer domain | `buyer.created` |
| Farm Kart App (8080) — Logistics domain | `shipment.created`, `shipment.delivered` |
| Farm Kart App (8080) — Warehouse domain | `warehouse.booked` |
| Farm Kart App (8080) — Market Price domain | `market.price.updated` |
| Farm Kart App (8080) — Product Catalog domain | `crop.listed` |

**Consumers:**

| Consumer | Listens to | Action |
|---|---|---|
| Farm Kart App (8080) — Admin module | All major domain topics | Persist `audit_logs` |
| Farm Kart App (8080) — Ordering (`farmkart-order-saga` group) | `payment.success`, `payment.failed` | Advance `Order.paymentStatus` (+ confirm on success) |
| Notification (8087) | `user.registered`, `farmer.*`, `order.created`, `payment.success`, `shipment.delivered` | SMS / Push / Email |
| Notification (8087) | `notification.triggered` | Template-based dispatch (existing) |

**Developer rule:** use `DomainEventPublisher.publish(topic, key, event)` in services — never raw `KafkaTemplate.send()` (ArchUnit-enforced outside `starter-common`).

---

## Architecture Overview

```
  React UI  ─────────────────────────────────── port 5173
       │
  ┌────┴────────────────────────────────────────────────────┐
  │             Farm Kart App (modular monolith)  :8080      │
  │                                                          │
  │  Farm Kart App · Farmer · Buyer · Logistics · Warehouse    │
  │  Market Price · Admin · Product Catalog · Reporting      │
  │  AI Advisory                                             │
  └──────────────────────────┬──────────────────────────────┘
                             │ Kafka (Event Bus)
        ┌────────────────────┴──────────────┐
        │                                   │
  Notification :8087                  Agent :8091
  (SMS/Email/Push consumer)           (LLM / OpenAI)
        │                                   │
  ┌─────┴───────────────────────────────────┴───────────────┐
  │                  Data Layer                              │
  │  MySQL (farmkart + notification + agent DBs)             │
  │  PostgreSQL (framework + warehouse-app)                  │
  │  Redis (cache/sessions)   Kafka Cluster   AWS S3         │
  └─────────────────────────────────────────────────────────┘
```

---

## Project Structure

```
FARM_CART_MICROSERVICE/
│
├── microservices_platform/                    ← ALL Java services live here (Maven reactor root)
│   ├── pom.xml                           ← Root Maven POM (Java 21)
│   ├── checkstyle.xml / pmd-ruleset.xml / spotbugs-exclude.xml / owasp-suppressions.xml
│   │
│   ├── farm-kart-contracts/    ← Wire contracts (dependency-free)
│   │   ├── FkTopics.java                 All Kafka topic constants
│   │   ├── FkBaseEvent.java              Event envelope
│   │   └── Domain events (FarmerCreatedEvent, OrderCreatedEvent, UserRegisteredEvent, etc.)
│   ├── starter-common/         ← Shared foundation
│   │   ├── ApiResponse, ApiError, ApiErrorCode, BusinessException
│   │   ├── DomainEventPublisher, FkKafkaAutoConfiguration
│   │   ├── DurableEventGuard + ProcessedEventStore (idempotent consumers)
│   │   ├── FkCacheNames.java             All Redis cache key constants
│   │   └── RedisConfig.java              Shared Redis/cache configuration
│   │
│   ├── common-rest/            ← REST config, exception handling, request tracing
│   │   ├── GlobalExceptionHandler        Safe API errors (no internal leaks)
│   │   ├── RequestIdFilter               X-Request-Id correlation
│   │   └── ApiResponseBodyAdvice         meta on every response
│   ├── framework/              ← Dynamic view/model metadata engine
│   │
│   ├── farm-kart-app/              ← Farm Kart App (runnable, port 8080)
│   │                                boots ALL domain modules below
│   │   ├── farm-kart-app-client
│   │   ├── farm-kart-app-repository
│   │   ├── farm-kart-app-services
│   │   └── farm-kart-app-rest
│   ├── farmer/                   ← Farmer domain module     (merged into :8080)
│   │   ├── farmer-client / farmer-repository / farmer-services / farmer-rest
│   ├── buyer/                    ← Buyer domain module      (merged into :8080)
│   ├── logistics/                ← Logistics domain module  (merged into :8080)
│   ├── warehouse/                ← Warehouse domain module  (merged into :8080)
│   ├── market-price/             ← Market Price domain module (merged into :8080)
│   ├── admin/                    ← Admin domain module      (merged into :8080)
│   ├── product-catalog/          ← Product Catalog domain module (merged into :8080)
│   ├── reporting/                ← Reporting domain module  (merged into :8080)
│   ├── ai-advisory/              ← AI Advisory domain module (merged into :8080)
│   │
│   ├── notification/           ← Notification Service (separate, port 8087)
│   ├── agent/                  ← AI Agent Service     (separate, port 8091)
│   │
│   ├── discovery-service/      ← Eureka registry      (port 8084)
│   │   └── discovery-service-rest/
│   ├── api-gateway/            ← Spring Cloud Gateway (port 8079)
│   │   └── api-gateway-rest/
│   │
│   ├── elasticsearch-manager/      ← Elasticsearch index mappings
│   ├── architecture-tests/         ← ArchUnit boundary guardrails (build-failing)
│   └── db-migration-tests/         ← Testcontainers migration tests (fresh + upgrade)
│
├── farm-kart-ui/                         ← React frontend          (port 5173)
├── farm-kart-mcp/                        ← MCP server (TypeScript)
├── docker/ · infra/ · scripts/ · docs/   ← Infra, deploy templates, tooling, docs
└── .github/                              ← CI/CD workflows
```

> Java build commands ab `microservices_platform/` ke andar chalte hain:
> `cd microservices_platform && mvn clean package`

Each domain follows the Farm Kart-style **4-layer** layout (no `farm-kart-` prefix on folders):
```
{service}/                         e.g. admin/, farmer/, farm-kart-app/
├── {service}-client/              DTOs, enums, request/response contracts
├── {service}-repository/          JPA entities, repositories, Flyway migrations
├── {service}-services/            Business logic, Kafka producers/consumers
└── {service}-rest/                Controllers (plain jar; merged domains have no own main class)
```

Only `farm-kart-app`, `notification`, `agent`, `discovery-service` and `api-gateway` produce runnable Spring Boot jars.

---

## Services & Responsibilities

**Deployables (5):**

| Deployable | Port | Role |
|---|---|---|
| **discovery-service** | 8084 | Netflix Eureka registry (Farm Kart-style) |
| **api-gateway** | 8079 | Spring Cloud Gateway — single entry (`/farm-kart/**`, `/notification-service/**`, `/agent-service/**`) via `lb://`; 3s/15s upstream timeouts, per-route circuit breakers (fast 503 fallback), per-IP Redis rate limiting (50 rps, env-tunable); declared routes only (locator off) |
| **Farm Kart App** (`farm-kart-app`) | 8080 | Farm Kart App + merged domains (MySQL `farmkart` + Postgres) |
| **Notification** | 8087 | SMS/Email/Push consumers |
| **Agent** | 8091 | LLM agent service |

Gateway traffic example: `http://localhost:8079/farm-kart/swagger-ui.html` → Eureka → farm-kart-app `:8080`.

### Observability

Every service exposes `/actuator/prometheus` (JVM, HTTP, named Hikari pools, Kafka
clients, circuit breakers, outbox gauges) and ships ECS JSON logs in prod. One
`requestId` correlates a request across the gateway, services, outbox and Kafka
consumers; OpenTelemetry tracing is wired and export is enabled per environment with
`TRACING_ENABLED=true`. Dev stack (Prometheus + Grafana + Jaeger, with baseline
alerts): `docker compose -f infra/observability/docker-compose.observability.yml up -d`.
Conventions: `docs/architecture/OBSERVABILITY.md`.

### Security

JWT auth is enforced by every service (not just the gateway): shared validation
filter, path→role RBAC registry (`/api/v1` only — build-enforced), Redis-backed
revocation. The agent forwards the caller's token so tool calls are authorized per
user. Prod resolves all secrets from env with no fallback (`JWT_SECRET`, DB
passwords, `OPENAI_API_KEY`, `CORS_ALLOWED_ORIGINS`) — missing vars fail startup.
The edge blocks `/actuator/**`, pins CORS to an allowlist and rate-limits per IP.
CI runs Gitleaks, CodeQL, dependency-review and OWASP Dependency-Check.
Conventions: `docs/architecture/SECURITY.md`.

### Testing

`./mvnw test` runs unit, API-contract, embedded-Kafka and ArchUnit suites with no
external dependencies; the Testcontainers suites (MySQL + PostgreSQL migrations,
outbox flow) run wherever Docker exists — CI always runs them. A live stack gets
`./scripts/e2e-smoke.sh` (edge contract: health, 401/403/404, auth round trip with
revocation) and `k6 run infra/perf/k6-login-and-browse.js` (SLO thresholds).
Conventions and layer map: `docs/architecture/TESTING.md`.
Without Eureka locally: `EUREKA_ENABLED=false GATEWAY_STATIC=1 ./dev-local-startup.sh`.

**Domain modules inside the Farm Kart App (all on :8080, context path `/farm-kart`):**

| Domain | API base | Key Features |
|---|---|---|
| **Farm Kart App** | `/api/v1/auth`, `/orders`, `/payments`, `/products`, `/vendors`, `/sheets` | Auth (JWT/OAuth2), Orders, Payments, S3 uploads, **publishes user/order/payment/sheet events** |
| **Farmer** | `/api/v1/farmers` | Farmer onboarding, farm details, verification, state/district search |
| **Buyer** | `/api/v1/buyers` | Buyer onboarding (Individual/Retailer/Exporter), profile management |
| **Logistics** | `/api/v1/shipments` | Shipment creation, tracking number, status updates |
| **Warehouse** | `/api/v1/warehouses` | Warehouse listing, cold storage, booking with auto cost calc |
| **Market Price** | `/api/v1/market-prices` | Mandi rate ingestion, latest prices, historical analytics |
| **Admin** | `/api/v1/admin/audit-logs` | Audit log storage, **Kafka audit consumer** (`PlatformAuditConsumer`) |
| **Product Catalog** | `/api/v1/catalog` | Crop categories, crop CRUD, full-text search, organic filter |
| **Reporting** | `/api/v1/reports` | Async report jobs (SALES, ORDER_SUMMARY, FARMER_ACTIVITY, etc.) |
| **AI Advisory** | `/api/v1/ai-advisory` | Crop recommendations by season/soil, demand & price forecasting |

---

## Event-Driven Architecture (Kafka)

All topics are centralised in `FkTopics.java` (`starter-common`).

### Topic registry

```
farmkart.user.registered          farmkart.farmer.created
farmkart.farmer.verified          farmkart.buyer.created
farmkart.crop.listed              farmkart.crop.updated
farmkart.order.created            farmkart.order.confirmed
farmkart.order.cancelled          farmkart.order.delivered
farmkart.payment.initiated        farmkart.payment.success
farmkart.payment.failed           farmkart.shipment.created
farmkart.shipment.delivered       farmkart.warehouse.booked
farmkart.market.price.updated     farmkart.notification.triggered
farmkart.sheet.uploaded           farmkart.audit.log.created
```

### Publish / consume pattern

```
┌─────────────┐   afterCommit    ┌───────────────┐   consume   ┌──────────────────┐
│  Service    │ ───────────────► │ Kafka (topic) │ ──────────► │ Admin / Notif    │
│  (producer) │ DomainEventPub.  │ FkBaseEvent   │  idempotent │ (consumer)       │
└─────────────┘                  └───────────────┘             └──────────────────┘
```

- **Publish:** `DomainEventPublisher` in `starter-common` — called from service layer after DB save.
- **Consume:** `@KafkaListener` in Admin (`PlatformAuditConsumer`) and Notification (`DomainNotificationConsumer`).
- **Idempotency:** `processed_domain_events` table + `DurableEventGuard` prevents duplicate processing on Kafka retry.

See **[Platform Engineering](#platform-engineering-api--events)** above for full file paths and producer/consumer tables.

---

## Redis Caching

All cache names centralised in `FkCacheNames.java`:

| Cache Key | Used By | Default TTL |
|---|---|---|
| `farmer:id`, `farmer:userId` | Farmer Service | 30 min |
| `buyer:id`, `buyer:userId` | Buyer Service | 30 min |
| `product:id`, `product:list`, `product:categories` | Product Catalog | 30 min |
| `mandi:latest`, `mandi:history` | Market Price | 30 min |
| `warehouse:available` | Warehouse | 30 min |
| `session:user`, `otp:code`, `token:refresh` | Farm Kart App | 30 min |
| `framework:model`, `framework:view` | Framework | 30 min |

---

## Database Migrations

Conventions follow Farm Kart `microservices_boot` (epoch + JIRA naming). See **[MIGRATION.md](MIGRATION.md)** for full rules.

### Naming

| Engine | Pattern | Example |
|--------|---------|---------|
| MySQL / PostgreSQL (Flyway) | `V{epoch}__{JIRA}.sql` | `V1740787200__FARM-004.sql` |
| Cassandra (per service) | `{epoch}_{JIRA}.cql` | `1740787200_FARM-100.cql` |
| Elasticsearch index | `V{epoch}__{index}.json` | `V1719506000__farmkart_crops.json` |

Create a new script: `./scripts/create-migration.sh mysql farmer FARM-123 "description"`

### Databases & Flyway locations

All merged domains migrate into the **single `farmkart` MySQL database**, one Flyway
run **per context** with its own history table (`flyway_schema_history_{context}`,
via `ContextFlywayRunner` in `FarmKartAppConfig`). Migration SQL lives per-domain in
each `-repository` module, in the engine-first layout
`db/migration/{mysql|postgresql}/{context}`. New files: `./mvnw migration:create
-Ddatabase=mysql -Dcontext=farmer [-Dname=…]` (see `MIGRATION.md`).

| DB | Owner | Migration Paths |
|---|---|---|
| farmkart (MySQL) | Farm Kart App | `db/migration/mysql/{core, farmer, buyer, logistics, warehouse, market_price, admin, product_catalog, reporting, ai_advisory}` |
| farmkart_framework (PostgreSQL) | Farm Kart App (framework datasource) | `db/migration/postgresql/framework` |
| farmkart_warehouse_app (PostgreSQL) | Farm Kart App (warehouse-app datasource) | `db/migration/postgresql/warehouse_app` |
| farmkart_notification (MySQL) | Notification Service | `db/migration/mysql/notification` |
| farmkart_agent (MySQL) | Agent Service | `db/migration/mysql/agent` |

Flyway settings (all services): `baseline-on-migrate`, `out-of-order`, `validate-on-migrate: true`.

### Other migration modules

| Module | Purpose |
|--------|---------|
| `microservices_platform/migration-maven-plugin/` | Migration generator: `./mvnw migration:create -Ddatabase=… -Dcontext=… [-Dname=…]` |
| `microservices_platform/elasticsearch-manager/` | Elasticsearch index templates (**not Solr**) |
| `microservices_platform/{service}/{service}-rest/cassandra/migration/` | Per-service Cassandra CQL scripts (reserved) |

---

## Tech Stack

| Layer | Technology |
|---|---|
| Language | Java 21 (Records, Pattern Matching, Text Blocks) |
| Framework | Spring Boot 3.3, Spring Security, Spring Data JPA |
| Build | Maven 3.9 — multi-module |
| Database | MySQL 8 + PostgreSQL 16 (framework) |
| Search | Elasticsearch 8.x (product catalog) |
| Event store | Cassandra (optional, per-service CQL migrations) |
| Cache / Sessions | Redis |
| Messaging | Apache Kafka (Confluent compatible) |
| Storage | AWS S3 |
| Migrations | Flyway (epoch + JIRA naming) |
| Security | JWT + OAuth2 + RBAC |
| API Docs | SpringDoc OpenAPI (Swagger UI) |
| Frontend | React + Vite |

---

## CI/CD

The full enterprise pipeline (PR quality gates, SonarCloud, security scans,
Docker builds, dev/qa/stage/prod deployments with manual production approval,
auto-rollback and Email/Slack/Teams notifications) is documented in
**[docs/CICD.md](docs/CICD.md)**.

Quick facts:

- One required status check — **`Quality Gate`** (`.github/workflows/pr-checks.yml`) — aggregates build, tests, Checkstyle/PMD/SpotBugs, SonarCloud gate, Gitleaks, CodeQL, license compliance, OWASP and Docker builds. A red pipeline blocks the merge.
- Branch protection for `main`/`develop` (2 approvals, code owners, up-to-date branch, no force push): `./scripts/setup-branch-protection.sh`
- Images: `ghcr.io/<owner>/<repo>/{farm-kart-app, notification, agent}` tagged `sha-<sha>` (immutable), branch names and `latest`.
- Deployments: `deploy-dev` (auto from `develop`), `deploy-qa` (manual), `deploy-stage` (auto from `main`), `deploy-prod` (manual + required reviewers + typed confirmation), `rollback` (manual, any env).

---

## Local Development

### Prerequisites

```
Java 21+    Maven 3.9+    MySQL 8 (user: farmkart / pass: farmkart)
Docker      (recommended — Kafka + Kafka UI via ./scripts/kafka-infra.sh start)
Redis on localhost:6379
```

### Kafka + Kafka UI (Provectus)

Local dev ships a **KRaft Kafka broker** and **[Provectus Kafka UI](https://github.com/provectus/kafka-ui)** for topic/consumer-group inspection.

```bash
./scripts/kafka-infra.sh start          # Kafka :9092 + UI :8099
./scripts/kafka-infra.sh topics         # list farmkart.* topics
./scripts/kafka-infra.sh health         # broker + UI health
./scripts/kafka-infra.sh stop
```

| Component | URL / endpoint |
|---|---|
| **Kafka UI** | http://localhost:8099 |
| Bootstrap (host JVM services) | `localhost:9092` |
| Bootstrap (Docker network) | `kafka:29092` |

Topics are **pre-created** from `FkTopics.java` on first start (`infra/kafka/scripts/init-topics.sh`).

**Production:** Kafka UI connects to AWS MSK / secured cluster — see `infra/kafka/README.md` and `infra/kafka/k8s/`.

```bash
# Prod (UI only — brokers external)
cp infra/kafka/.env.example infra/kafka/.env   # fill SASL + UI password
./scripts/kafka-infra.sh start prod
```

`dev-local-startup.sh` auto-starts Kafka when Docker is available (`START_KAFKA=0` to skip).

### Start all services

```bash
./dev-local-startup.sh           # spring.profiles.active=dev (default)
SPRING_PROFILE=prod ./dev-local-startup.sh   # prod profile locally
./prod-local-startup.sh          # shorthand for prod profile
SKIP_BUILD=1 ./dev-local-startup.sh  # skip Maven build
./dev-local-stop.sh              # stop all
```

### Spring profiles (`dev` / `prod`)

Every microservice uses `application.yml` (base) + profile-specific overrides:

| File | Purpose |
|---|---|
| `application.yml` | Shared defaults (all environments) |
| `application-dev.yml` | Debug logging, Swagger enabled, console SMS, dev Kafka groups |
| `application-prod.yml` | Swagger off, stricter Flyway, larger pools, secrets required |
| `config/application-*-common.yml` | Shared profile rules in `starter-common` |

```bash
# Single service (JAR)
java -jar farm-kart-app-rest.jar --spring.profiles.active=dev
java -jar farm-kart-app-rest.jar --spring.profiles.active=prod

# Docker
SPRING_PROFILES_ACTIVE=prod docker compose up farm-kart-app
```

| Setting | `dev` | `prod` |
|---|---|---|
| Swagger / OpenAPI | Enabled | Disabled |
| Logging | `DEBUG` for `com.farmkart` | `WARN` root, `INFO` app |
| Flyway validate | Relaxed | Strict |
| JWT secret | Dev default | **`JWT_SECRET` required** |
| SMS | `console` | `fast2sms` (or env) |
| Kafka consumer groups | `*-dev` suffix | Production names |

### Swagger UIs

| Service | Swagger UI |
|---|---|
| Farm Kart App (all domains) | http://localhost:8080/farm-kart/swagger-ui.html |
| Notification | http://localhost:8087/notification-service/swagger-ui.html |
| Agent | http://localhost:8091/agent-service/swagger-ui.html |
| React UI | http://localhost:5173 |
| **Kafka UI (Provectus)** | http://localhost:8099 |

---

## Environment Variables

| Variable | Default | Used by |
|---|---|---|
| `SPRING_PROFILE` / `SPRING_PROFILES_ACTIVE` | `dev` (local) / `prod` (Docker default) | All services |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | All services |
| `KAFKA_UI_PORT` | `8099` | Kafka UI (dev/prod) |
| `KAFKA_UI_USERNAME` / `KAFKA_UI_PASSWORD` | — | Prod Kafka UI login |
| `REDIS_HOST` / `REDIS_PORT` | `localhost` / `6379` | All services |
| `DB_HOST` / `DB_PORT` | `localhost` / `3306` | dev-local-startup |
| `DB_USER` / `DB_PASS` | `farmkart` / `farmkart` | dev-local-startup |
| `AWS_REGION` | `ap-south-1` | Farm Kart App |
| `AWS_ACCESS_KEY_ID` | — | Farm Kart App |
| `AWS_SECRET_ACCESS_KEY` | — | Farm Kart App |
| `AWS_S3_BUCKET` | `farmkart-uploads` | Farm Kart App |

---

## Master Admin

The **Master Admin** role holds super-admin privileges and bypasses all role-based API restrictions across every microservice.

### Role hierarchy

| Role | Scope |
|---|---|
| `MASTER_ADMIN` | Full access to every API — no restrictions |
| `VENDOR` | Products, orders, vendors, warehouses |
| `DISTRIBUTOR` | Shipments, warehouses, catalog |
| `RESELLER` | Vendor + order + shipment paths |
| `BUYER` | Buyers, orders, catalog, market prices |
| `SELLER` | Farmers, vendors, warehouses, advisory |
| `CUSTOMER` | Buyer-facing paths (catalog, orders) |

### How the bypass works

```
Bearer JWT
  → JwtAuthenticationFilter  (parses role from token)
  → FkRoleAuthorizationManager
       │
       ├─ MASTER_ADMIN? → ALLOW immediately (all 7 acceptance criteria met)
       ├─ Public path?  → ALLOW (/api/v1/auth/*, /api/v1/currencies, Swagger)
       └─ Else          → check FkApiRoleRegistry (path → allowed roles)
```

### Register a Master Admin

```http
POST /farm-kart-app/api/v1/auth/register
Content-Type: application/json

{
  "name": "Platform Admin",
  "email": "admin@farmkart.com",
  "mobile": "9999999999",
  "password": "strongPassword@123",
  "role": "MASTER_ADMIN"
}
```

### Use the Master Admin token

The token returned works on **every** endpoint (all domain APIs on :8080, plus notification/agent services):

```http
Authorization: Bearer <master_admin_token>

# Vendor API
GET /farm-kart-app/api/v1/vendors

# Buyer API
GET /farm-kart-app/api/v1/buyers/1

# Warehouse booking
POST /farm-kart-app/api/v1/warehouses/smart-book

# Admin audit logs
GET /farm-kart-app/api/v1/admin/audit-logs

# Farmer onboard
POST /farm-kart-app/api/v1/farmers/onboard
```

### Implementation files

| Component | Module / path |
|---|---|
| `FkUserRoleEnum` (7 roles + MASTER_ADMIN bypass flag) | `starter-common/.../enums/` |
| `FkApiRoleRegistry` (path → allowed roles map) | `starter-common/.../security/` |
| `FkRoleAuthorizationManager` (Master Admin bypass logic) | `common-rest/.../security/` |
| `JwtAuthenticationFilter` (JWT → `FkUserPrincipal`) | `common-rest/.../security/` |
| `FkSecurityAutoConfiguration` (shared `SecurityFilterChain`) | `common-rest/.../security/` |
| `FkSecurityAutoConfiguration.imports` (auto-loads on all services) | `common-rest/resources/META-INF/spring/` |

> **Note:** The Farm Kart App, Notification and Agent services must share the same `JWT_SECRET` environment variable so the Master Admin token is accepted everywhere.

---

## Security

- JWT Authentication (HS512, configurable expiry)
- OAuth2 Social Login (Google)
- Role-Based Access Control — 7 roles (`MASTER_ADMIN`, `VENDOR`, `DISTRIBUTOR`, `RESELLER`, `BUYER`, `SELLER`, `CUSTOMER`)
- Master Admin bypasses all role restrictions (see [Master Admin](#master-admin) section)
- OTP-based phone verification
- Audit logging via Admin Service (REST + **Kafka event consumer**)
- **Safe API errors** — internal exceptions logged server-side only; clients receive structured `ApiError` codes

---

## Future Enhancements

- API Gateway (Spring Cloud Gateway or AWS API Gateway)
- Service Discovery (Consul / Eureka)
- Circuit Breaker (Resilience4j)
- Distributed Tracing (Zipkin / Jaeger)
- Kubernetes Helm charts
- Cassandra keyspace provisioning for catalog event tracking
- Flutter mobile app
- ML model integration for AI Advisory (Python/FastAPI sidecar)
- Blockchain supply chain tracking
