# FARMKART — Service & Context Dependency Matrix

> Phase 2 design — 2026-12-22. Who talks to whom, how, and what is allowed.
> "Context" = bounded context per `SERVICE_BOUNDARIES.md`; deployment per stage in
> `TARGET_ARCHITECTURE.md` §2.

## 1. Synchronous (REST) dependencies

### Today (verified)

| Caller | Callee | Path | Notes |
|---|---|---|---|
| farm-kart-ui | api-gateway | `/farm-kart/**`, `/notification-service/**`, `/agent-service/**` | only entry point |
| farm-kart-mcp | api-gateway | same | |
| api-gateway | farm-kart-app / notification / agent | `lb://` via Eureka | pass-through, no edge auth |
| agent | farm-kart-app | `farmkart.services.*-url` (all → :8080/farm-kart) | tool executors; **no timeout/CB today** |
| farm-kart-app internal | in-process Java calls | — | domains call each other's *services* only via events today; no cross-domain service injection found |

### Target rules

- Clients → gateway only. Gateway → services only.
- Service→service sync allowed **only** for: agent → {farm-kart-app, catalog,
  fulfillment} read-mostly tool calls, with timeout + circuit breaker + service
  credential. No other sync service→service edge is permitted without an ADR.
- No context reads another context's tables (reporting is the one current violator to
  fix during schema separation — Phase 5).
- Every sync edge must declare: timeout, retry policy (idempotent GETs only),
  fallback behaviour.

## 2. Asynchronous (Kafka) dependencies

### Today — topics with live traffic (producer → consumers)

| Topic | Producer | Consumers | Idempotency |
|---|---|---|---|
| `farmkart.user.registered` | Identity (AuthService) | Notification, Admin-Audit | durable guard both |
| `farmkart.farmer.created` | Farmer | Notification, Admin-Audit | ✔ |
| `farmkart.farmer.verified` | Farmer | Notification, Admin-Audit | ✔ |
| `farmkart.buyer.created` | Buyer | Admin-Audit | ✔ |
| `farmkart.order.created` | Ordering | Notification, Admin-Audit | ✔ |
| `farmkart.order.cancelled` | Ordering | Admin-Audit | ✔ |
| `farmkart.payment.success` | Payments | Notification, Admin-Audit, Ordering saga (`farmkart-order-saga`) | ✔ |
| `farmkart.payment.failed` | Payments | Ordering saga (`farmkart-order-saga`) | ✔ |
| `farmkart.shipment.created` | Fulfillment (logistics) | Admin-Audit | ✔ |
| `farmkart.shipment.delivered` | Fulfillment (logistics) | Notification, Admin-Audit | ✔ |
| `farmkart.warehouse.booked` | Fulfillment (warehouse) | Notification, Admin-Audit | ✔ |
| `farmkart.warehouse.live.location` | Fulfillment (warehouse) | Notification | ✔ |
| `farmkart.market.price.updated` | Market Price | — (no consumer yet) | — |
| `farmkart.crop.listed` | Catalog | — (no consumer yet) | — |
| `farmkart.sheet.uploaded` / `farmkart.media.uploaded` | core SheetUploadProducer | core (in-process pipeline) | — |
| `farmkart.notification.triggered` | (any service — inbound command) | Notification | ✔ |

### Declared but unpublished (19 constants in `FkTopics`) — to trim or implement

`user.role.changed`, `farm.updated`, `crop.updated`, `crop.delisted`,
`order.confirmed`, `order.delivered`, `payment.initiated`,
`payment.settlement.completed`, `shipment.picked_up`, `warehouse.released`,
`insurance.requested`, `loan.requested`, `audit.log.created`, `agent.task.created`,
`agent.task.completed`.
Rule going forward: a topic constant exists only if a producer emits it or an ADR marks
it reserved with an owner.

### Target additions

| Topic | Producer | New consumers | Purpose |
|---|---|---|---|
| `order.created` | Ordering (outbox) | Payments (create pending payment) | replace in-process coupling |
| `payment.success/failed` | Payments (outbox) | Ordering (status saga) | explicit order-payment saga |
| `order.confirmed` | Ordering | Fulfillment (auto-create shipment), Notification | complete the lifecycle |
| `crop.listed/updated/delisted` | Catalog | Catalog-search reindexer, Reporting | post-extraction index feed |
| every topic | — | `<topic>.DLT` | dead-letter per consumer group |

## 3. Data-store dependency matrix

| Context | MySQL `farmkart`* | PG `farmkart_framework` | PG `farmkart_warehouse_app` | MySQL `farmkart_notification` | MySQL `farmkart_agent` | Redis | Elasticsearch | S3 |
|---|---|---|---|---|---|---|---|---|
| Identity & Access | ✔ own schema | — | — | — | — | OTP, revocation | — | — |
| Farmer / Buyer | ✔ | — | — | — | — | cache | — | — |
| Catalog & Search | ✔ | — | — | — | — | cache | ✔ private index | media |
| Ordering / Payments | ✔ | — | — | — | — | — | — | — |
| Market Price | ✔ | — | — | — | — | cache | — | — |
| Fulfillment | ✔ | — | ✔ | — | — | — | — | photos |
| Reporting / Admin / AI-Advisory | ✔ | — | — | — | — | — | — | — |
| Framework | — | ✔ | — | — | — | — | — | — |
| Notification | — | — | — | ✔ | — | ✔ | — | — |
| Agent | — | — | — | — | ✔ | ✔ | — | — |
| Sheet uploads (core) | ✔ | — | — | — | — | — | — | ✔ (closing local-dir gap) |

\* Stage 1 turns "one shared schema" into one-schema-per-context within the same
instance (`fk_identity`, `fk_farmer`, `fk_buyer`, `fk_catalog`, `fk_ordering`,
`fk_payments`, `fk_market_price`, `fk_fulfillment`, `fk_reporting`, `fk_admin`,
`fk_ai_advisory`), each with its own Flyway history. Extraction later moves a schema to
its own instance without changing ownership.

## 4. Build-time (Maven) dependency rules

Target tiers (Phase 3; current graph in `DEPENDENCY_ANALYSIS.md`):

```
contracts tier     {domain}-events / {domain}-api      ← depends on: nothing internal (Jackson/validation only)
platform tier      starter-common, common-rest          ← depends on: nothing internal; NEVER names a domain
business tier      {domain}-client/repository/services/rest ← platform + own contracts + others' contracts ONLY
deployable tier    *-rest apps (farm-kart-app, catalog-service, …) ← business modules it hosts
```

Enforced by ArchUnit (build-failing) from Stage 1:
1. No `com.farmkart.{domainA}..` → `com.farmkart.{domainB}..` imports (A≠B).
2. Platform packages reference no domain packages and contain no domain event/role
   definitions (forces the starter-common split).
3. Controllers do not return JPA entities; repositories accessed only from their own
   context's services.
4. Only deployable modules may depend on `-rest` modules.

## 5. Failure-propagation matrix (target)

| If this fails… | May degrade | Must NOT affect | Mechanism |
|---|---|---|---|
| Elasticsearch | Catalog search | Ordering, Payments, Identity | CB + DB fallback listing |
| Kafka | notifications, audit, projections (lag) | all sync APIs; publishers keep committing | outbox buffers events |
| Notification svc | message delivery | every business flow | consumer-only |
| Agent svc / OpenAI | agent chat | everything else | isolated service + CB |
| Redis | OTP login, revocation check, caches | password/OAuth login paths; ordering | per-feature fallback policy (ADR-0007) |
| One farm-kart-app replica | capacity | availability | ≥2 replicas + LB health checks |
| Gateway instance | — | availability | ×2 behind LB |
| MySQL primary | all commerce writes | notification/agent (own DBs) | the accepted Stage 1 SPOF → managed HA DB |
