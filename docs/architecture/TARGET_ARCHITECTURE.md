# FARMKART — Target Architecture

> Phase 2 design — 2026-12-22. Grounded in the Phase 1 audit
> (`CURRENT_ARCHITECTURE.md`, `ARCHITECTURE_GAP_ANALYSIS.md`). Decisions are recorded as
> ADRs in `architecture-decisions/`; per-service contracts live in
> `SERVICE_BOUNDARIES.md`; interaction rules in `SERVICE_DEPENDENCY_MATRIX.md`.
> Status: **proposed — no structural refactoring until approved.**

---

## 1. Design principles

1. **Evolve, don't rewrite.** The audit found a modular monolith with *clean, respected*
   boundaries (no cross-domain imports, no cross-domain FKs). That is an asset. The
   target is not "18 microservices"; it is a platform where any bounded context *can*
   be extracted in weeks when evidence demands it, and is not extracted before.
2. **Boundaries follow business capabilities and data ownership**, not module counts.
   A context owns its tables, its API namespace, its events, and its failure modes.
3. **No distributed transactions.** Cross-context consistency is eventual, via domain
   events with an outbox; within a context, local ACID transactions.
4. **Complexity must pay rent.** Every new runtime component (service, broker, store)
   needs a trigger written down in an ADR before it is built.
5. **Contracts outlive deployment topology.** API paths (`/api/v1/...`), event schemas
   and ownership stay identical whether a context lives inside farm-kart-app or in its
   own process — so extraction never breaks clients.

## 2. Target landscape

### Stage model (the roadmap *is* the architecture)

```
Stage 0 — TODAY            Stage 1 — HARDENED CORE          Stage 2 — FIRST EXTRACTIONS     Stage 3 — ON DEMAND
─────────────────          ───────────────────────          ───────────────────────────     ───────────────────
farm-kart-app ×1           farm-kart-app ×N (replicas)      farm-kart-app ×N                farm-kart-app (orders,
  all 10 domains             + tests, ArchUnit                - catalog & search              payments, identity…)
notification               + outbox, DLQ                     - fulfillment tracking         + identity-service*
agent                      + metrics/traces/logs           catalog-service ×N              + order/payment svc*
gateway, eureka            + per-domain DB schemas          fulfillment-service ×N         (*only if triggers in
                           + hardened gateway + LB          notification, agent              ADR-0002 fire)
                           notification, agent              gateway ×2
```

### Stage 2+ component view

```
                        ┌──────────────┐   ┌──────────────┐
   farm-kart-ui         │  API Gateway │   │ farm-kart-mcp │
   (React SPA) ───────► │  ×2, authN,  │ ◄─┤ (TypeScript)  │
                        │  rate-limit  │   └──────────────┘
                        └──────┬───────┘
      ┌────────────────┬───────┴─────────┬──────────────────┬───────────────┐
      ▼                ▼                 ▼                  ▼               ▼
┌────────────┐  ┌───────────────┐  ┌─────────────┐  ┌──────────────┐ ┌───────────┐
│farm-kart-  │  │ catalog-      │  │ fulfillment-│  │ notification │ │  agent    │
│app ×N      │  │ service ×N    │  │ service ×N  │  │ service      │ │  service  │
│ identity   │  │ crops+products│  │ warehouse + │  │              │ │ (LLM)     │
│ farmer     │  │ categories    │  │ logistics + │  └──────┬───────┘ └─────┬─────┘
│ buyer      │  │ search (ES)   │  │ live-geo    │         │           sync, read-only
│ orders     │  └──────┬────────┘  └──────┬──────┘         │           tool calls
│ payments   │         │ MySQL/PG + ES    │ PostgreSQL     │ MySQL         │
│ marketprice│         └──────────────────┴────────────────┴───────────────┘
│ admin,rep. │                        ▲
│ ai-advisory│    Kafka (outbox → topics → DLT) — all domain events
│ framework  │ ◄──────────────────────┴─────────────────────────────►
└────┬───────┘
     │ MySQL (schema-per-domain) + PG (framework, warehouse-app) + Redis
```

## 3. Bounded contexts and the 16 requested capability areas

Full service cards in `SERVICE_BOUNDARIES.md`; verdict rationale in ADR-0003.

| Capability (from brief) | Bounded context | Deployment (Stage 1 → 3) | Verdict |
|---|---|---|---|
| Identity & access mgmt | **Identity & Access** | in farm-kart-app → own service only on trigger | Own context now; auth is already cohesive (JWT/OTP/OAuth/revocation). Extraction trigger: 2nd first-party client platform or compliance isolation |
| User management | **Identity & Access** | same | *Not* a separate service — users/roles/refresh-tokens are one transactional unit with auth |
| Farmer management | **Farmer** | in farm-kart-app | Stays; low traffic, clean module |
| Buyer management | **Buyer** | in farm-kart-app | Stays; same |
| Product catalog | **Catalog & Search** | **extraction candidate #1** | Unify today's *two* catalogs (core `products`/`categories` + catalog `crops`) under one context first |
| Search | **Catalog & Search** | with catalog | Search is a capability of catalog, not a service; ES is its private index |
| Order management | **Ordering** | in farm-kart-app | The transactional heart — extracted *last*, if ever (ADR-0002) |
| Payment management | **Payments** | in farm-kart-app | Own context (payments, payouts, settlements); extraction trigger: real PSP integration / PCI scope |
| Inventory management | capability inside **Catalog/Ordering** | — | **No inventory service.** Today inventory = `products.stock`. Introduce reservation semantics (reserve on order, release on cancel) via events; a service only if multi-warehouse allocation becomes real |
| Warehouse management | **Fulfillment** (warehouse side) | **extraction candidate #2** | Bookings, ratings, photos + live geo telemetry; already half-separated (own PG DB) |
| Logistics | **Fulfillment** (shipment side) | with warehouse tracking | Shipments + live location form one operational capability; splitting them would create a chatty pair |
| Pricing | capability, not a context | — | **No pricing service.** No pricing engine exists; price is an attribute on listings. Revisit only for dynamic/negotiated pricing |
| Market price | **Market Price** | in farm-kart-app | Read-heavy reference data (mandi prices); scaling path is cache + read replica, not extraction |
| Notification | **Notification** | already separate ✔ | Keep; absorb `SmsGateway` ownership from starter-common |
| Reporting | **Reporting** | in farm-kart-app | Becomes event-fed read models over time; never queries other contexts' tables directly |
| AI advisory | **AI Advisory** | in farm-kart-app | Low volume; stays. The **Agent** (LLM, separate service today) remains separate ✔ |

Supporting (non-business) contexts: **Admin & Audit** (event-fed audit log, stays in
app), **Framework** (metadata/grid engine — internal library + its PG DB, never a
service), **Platform** (gateway, discovery, observability, Kafka).

## 4. Communication architecture (ADR-0006)

**Synchronous (REST/JSON over the gateway)** — only where the caller needs the answer
to proceed:
- UI / MCP → gateway → services. No client ever calls a service directly.
- agent → farm-kart-app: read-mostly tool calls; must carry timeouts + circuit breaker
  + the end-user's JWT (today) / service credential (Stage 2).
- **Forbidden**: synchronous service→service call chains for business workflows; a
  context calling another context's database; the gateway auto-routing unregistered
  paths (discovery locator OFF).

**Asynchronous (Kafka domain events)** — the default for cross-context effects:
- Publishers write to a **transactional outbox** in the same local transaction as the
  state change; a relay publishes to Kafka (ADR-0004). Direct `KafkaTemplate` publishes
  from `@Transactional` methods are banned once the outbox lands.
- Envelope: `FkBaseEvent` gains `version` and `correlationId`; topics stay
  `farmkart.<context>.<fact>` as in `FkTopics`.
- Consumers: idempotent via the (de-duplicated, shared) durable guard; per-consumer
  retry with backoff, then dead-letter topic `<topic>.DLT`.
- Topic registry is trimmed to topics that have a publisher; the 19 currently-unused
  constants (insurance, loans, settlements, …) are removed or marked reserved —
  a contract nobody emits is documentation debt.

## 5. Data architecture (ADR-0005)

| Rule | Stage 1 | Stage 2+ |
|---|---|---|
| Ownership | Each context owns its tables exclusively (already true) — now enforced: **one MySQL schema per context** inside the existing instance, one Flyway history each | Extracted services take their schema to a dedicated instance via expand-and-contract + dual-write window |
| Engines | Chosen per service, deliberately: MySQL for core/notification/agent, PostgreSQL for framework/warehouse-app stays | New services pick one engine; **no forced dual-engine portability** (dual-engine support only where a deployment requirement is documented) |
| Migrations | Flyway everywhere; `validateOnMigrate` turned ON; epoch versions + `outOfOrder` kept for merge-friendliness; never edit applied migrations | Migration testing per engine with Testcontainers; forward-fix rollbacks only |
| Cross-context reads | Via the owning context's API or by subscribing to its events into a local read model (reporting, admin audit already do this) | Same — extraction changes nothing for consumers |
| Search | ES index `farmkart_crops` is Catalog's private projection, rebuilt from its DB; `elasticsearch-manager` mappings join the Catalog module and are applied by a startup/CI job, not by hand | — |
| Dormant tech | The unused Cassandra CQL file and ES tracker SQL are removed (or an ADR justifies them) | — |

## 6. Platform services

| Concern | Target | Notes |
|---|---|---|
| Edge | Spring Cloud Gateway ×2 behind an LB; JWT verification + rate limiting + CORS allow-list at the edge; discovery-locator disabled; per-route timeouts | Services keep their own authz (defense in depth), rules owned per service, not in starter-common (ADR-0007) |
| Discovery | Eureka stays for now (works, team knows it); revisit vs static routes/K8s DNS at the Stage 3 orchestration decision | The `static-routing` profile already proves the escape hatch |
| Configuration | Env-vars + profiles stay (no config server yet — one more runtime SPOF without a demonstrated need); secrets move from `.env` files to a secrets manager when the deployment platform is chosen | Deliberate non-goal for Stage 1 |
| Observability | Micrometer→Prometheus + Grafana; OpenTelemetry tracing with W3C propagation over HTTP **and** Kafka; JSON logs (logstash encoder) with `traceId`/`requestId`; dashboards per context, not per JVM | Prerequisite for every extraction decision |
| Resilience | Resilience4j: circuit breakers + timeouts on agent→app, app→ES, app→SMS/S3; Kafka `DefaultErrorHandler` + DLT; bulkhead the live-location consumer | |
| Messaging | Kafka: 3-node target in prod (single node acceptable through Stage 1 with documented risk); partitions sized per topic; schema/compat checks in CI | |

## 7. Deployment target

- **Stage 1**: same compose-based pipeline, but: replicated farm-kart-app + gateway
  behind an LB (two hosts minimum), resource limits, managed/replicated MySQL & Redis,
  remote state for uploads confirmed S3-only. CI/CD pipeline unchanged (it is already
  good); deploy workflow gains per-replica rolling restart.
- **Stage 2+**: when replica/service count makes compose the bottleneck, move to
  Kubernetes (Helm charts; the team already maintains k8s manifests for Kafka UI).
  This is an operational decision gated by ADR-0002 triggers, not a default.
- Images per deployable (5 today → 7 at Stage 2); DB migration jobs run before
  rollout (Flyway as init step), never during request serving.

## 8. API evolution

- `/api/v1` namespace per context is the stable contract; extraction moves the
  implementation behind the same gateway route (strangler), so clients never notice.
- OpenAPI specs exported per context as CI artifacts + diff-checked (fail on breaking
  change without a version bump).
- Consumer-driven contract tests (Spring Cloud Contract or Pact) become mandatory for
  any context on the extraction track — producer side lives with the context, consumer
  side with UI/MCP/agent.
- Breaking changes: new `/api/v2/...` endpoint + deprecation window; never in-place.

## 9. Non-goals (explicitly rejected for now)

- A microservice per existing Maven module (farmer-service, buyer-service, …): no
  scaling, failure-isolation or deployment evidence supports 10+ deployables; it would
  multiply the HA problem found in the audit.
- Inventory, pricing, user-management, search as standalone services (see §3).
- CQRS/event-sourcing frameworks, service mesh, config server, Cassandra: no present
  requirement; each needs a future ADR with a trigger.
- Dual-engine (MySQL+PostgreSQL) portability for every service: cost without a stated
  deployment requirement; engine choice is per service (ADR-0005).

## 10. Traceability

| Audit gap | Addressed by |
|---|---|
| G-01 tests | Stage 1 entry criteria (Phase 10 plan) |
| G-02 monolith deployment | Stage model + ADR-0002 |
| G-03 single points of failure | §7 Stage 1, gateway ×2, LB |
| G-04 shared DB | §5 schema-per-context (ADR-0005) |
| G-05 outbox/DLQ/versioning | §4 (ADR-0004) |
| G-06 structure/enforcement | ArchUnit in Stage 1; hexagonal only for extracted services |
| G-07 edge security | §6 + ADR-0007 |
| G-08 observability | §6 |
| G-09 resilience | §6 |
| G-10 engine strategy | §5 (ADR-0005) |
| G-11 API evolution | §8 |
| G-12 starter-common shape | contracts split (ADR-0004, Phase 3) |
