# FARMKART — Service Boundaries (Bounded-Context Cards)

> Phase 2 design — 2026-12-22. One card per bounded context: responsibility, API,
> data, events, dependencies, scaling and failure strategy. "Deployment" states where
> the context runs per stage (see `TARGET_ARCHITECTURE.md` §2). Event names reference
> `FkTopics`. Status: proposed.
>
> Legend — **D**: deployment · **API**: owned REST namespace · **DB**: owned data ·
> **Pub/Sub**: events published / consumed · **Ext**: external dependencies.

---

## 1. Identity & Access  *(merges requested "identity & access mgmt" + "user management")*

- **Responsibility**: registration, login (password, OTP, Google/Microsoft OAuth), JWT
  issuing & refresh, logout/revocation, roles (`UserRoleEnum`), user profile lifecycle.
- **D**: inside farm-kart-app (Stage 1–2). Extraction trigger: a second first-party
  client platform, SSO/compliance isolation, or auth QPS dominating the app.
- **API**: `/api/v1/auth/**` (public), user/role admin endpoints.
- **DB**: `users`, `refresh_tokens` (MySQL, schema `fk_identity` after Stage 1 split).
  OTP + revocation state in Redis (TTL-based).
- **Pub**: `USER_REGISTERED`; `USER_ROLE_CHANGED` (reserved — emit when role admin UI lands).
- **Sub**: none.
- **Ext**: SMS gateway (via Notification, see card 12), Google/Microsoft OAuth, Redis.
- **Scaling**: stateless; scales with app replicas. Redis is the shared dependency to size.
- **Failure**: Redis down ⇒ OTP + revocation checks degrade — decide fail-closed for
  revocation (deny) vs fail-open (accept unexpired JWTs) in ADR-0007; token parse errors
  must be counted (metric), not silently swallowed.

## 2. Farmer

- **Responsibility**: farmer onboarding, farm profiles, verification workflow.
- **D**: inside farm-kart-app; no extraction trigger foreseen.
- **API**: `/api/v1/farmers/**` · **DB**: farmer tables (schema `fk_farmer`).
- **Pub**: `FARMER_CREATED`, `FARMER_VERIFIED`; `FARM_UPDATED` reserved.
- **Sub**: none. · **Ext**: none.
- **Scaling**: low write volume; nothing special.
- **Failure**: self-contained; verification is a state machine on its own tables.

## 3. Buyer

- Mirror of Farmer. **API**: `/api/v1/buyers/**` · **DB**: schema `fk_buyer` ·
  **Pub**: `BUYER_CREATED` · **Sub/Ext**: none.

## 4. Catalog & Search  *(requested "product catalog" + "search" — extraction candidate #1)*

- **Responsibility**: what can be bought/sold — crop taxonomy (`crops`,
  `crop_categories`), marketplace listings (today: core `products`/`categories` with
  `stock`), vendor listings, and full-text/geo search (private ES index
  `farmkart_crops`).
- **Boundary debt to resolve first (Phase 3/4 work, pre-extraction)**: the platform has
  **two catalog models** — core `products`+`categories` (owned by farm-kart-app with
  stock) and product-catalog `crops`+`crop_categories` (with ES). Target: one Catalog
  context owning both taxonomies and listings; stock moves to *reservation* semantics
  shared with Ordering (see card 6/7).
- **D**: inside farm-kart-app → **first extraction** (read-heavy, ES isolation,
  independent scaling; see ADR-0002 triggers).
- **API**: `/api/v1/catalog/**`, `/api/v1/products/**` (+ search endpoints).
- **DB**: schema `fk_catalog` (engine decision at extraction — stays MySQL by default);
  ES index is a rebuildable projection, mappings versioned in-repo
  (absorbs `elasticsearch-manager`).
- **Pub**: `CROP_LISTED`; `CROP_UPDATED`/`CROP_DELISTED` reserved — must be emitted once
  consumers exist (search reindex, reporting).
- **Sub**: (post-split) `ORDER_CREATED`/`ORDER_CANCELLED` if stock reservation lands here.
- **Ext**: Elasticsearch.
- **Scaling**: replicas + ES; cache hot categories in Redis; reads ≫ writes.
- **Failure**: ES down ⇒ degrade to DB-backed basic listing (circuit breaker, fallback
  query), never cascade into ordering; index rebuilt from DB at any time.

## 5. Market Price

- **Responsibility**: external mandi price reference data; price history queries.
- **D**: inside farm-kart-app. Not an extraction candidate — scaling path is caching.
- **API**: `/api/v1/market-prices/**` · **DB**: `mandi_prices` (schema `fk_market_price`).
- **Pub**: `PRICE_UPDATED` · **Sub**: none.
- **Ext**: future external price feeds (ingestion job, idempotent upserts).
- **Scaling**: read-heavy reference data → Redis cache + (later) MySQL read replica.
- **Failure**: stale prices are acceptable (show as-of timestamp); feed failures alert,
  don't block.

## 6. Ordering

- **Responsibility**: cart→order lifecycle (create, confirm, cancel, deliver),
  order items, totals/currency; the platform's transactional heart.
- **D**: inside farm-kart-app; **extracted last, if ever** (ADR-0002) — extraction
  trigger: order write volume or isolation needs that replicas + DB tuning can't meet.
- **API**: `/api/v1/orders/**` · **DB**: `orders`, `order_items` (schema `fk_ordering`).
- **Pub**: `ORDER_CREATED`, `ORDER_CANCELLED` (today); `ORDER_CONFIRMED`,
  `ORDER_DELIVERED` to be emitted when the state machine is completed. All via outbox.
- **Sub**: `PAYMENT_SUCCESS`/`PAYMENT_FAILED` (order status progression),
  `SHIPMENT_DELIVERED` (delivery confirmation) — today these transitions are implicit/
  in-process; they become explicit consumers as part of the saga design below.
- **Ext**: none directly.
- **Inventory note** *(requested "inventory management")*: inventory remains a
  **capability, not a service** — `products.stock` becomes reserve-on-order /
  release-on-cancel/timeout, implemented as a local transaction while Catalog+Ordering
  share the monolith, and as a reservation saga (`ORDER_CREATED` → reserve →
  `STOCK_RESERVED`/`STOCK_REJECTED`) only after Catalog is extracted.
- **Scaling**: app replicas; hot path kept synchronous-local; everything downstream async.
- **Failure**: order placement must not depend on notification, reporting, audit, search
  (already true — they are consumers). Payment confirmation is eventual: orders sit in
  `PENDING_PAYMENT` with timeout-cancel (saga, ADR-0006).

## 7. Payments

- **Responsibility**: payment records, status transitions, payouts and (future)
  settlements with PSP integration.
- **D**: inside farm-kart-app; logical separation enforced now (own schema
  `fk_payments`: `payments`, `payouts`). Extraction trigger: real PSP/PCI scope or
  independent reconciliation workloads.
- **API**: `/api/v1/payments/**`.
- **Pub**: `PAYMENT_SUCCESS`, `PAYMENT_FAILED` (today); `PAYMENT_INITIATED`,
  `SETTLEMENT_COMPLETED` reserved for the PSP integration. Outbox mandatory — a lost
  `PAYMENT_SUCCESS` is the worst dual-write in the platform.
- **Sub**: `ORDER_CREATED` (create pending payment) — currently in-process.
- **Ext**: PSP (future) — behind an anti-corruption adapter with idempotency keys.
- **Scaling**: write path small; reconciliation batch isolated from request path.
- **Failure**: PSP callbacks must be idempotent and signature-verified; never trust
  client-reported payment status (current `PaymentService` accepts a raw status string
  from the request — flagged for Phase 9 security work).

## 8. Fulfillment  *(requested "warehouse management" + "logistics" — extraction candidate #2)*

- **Responsibility**: warehouse directory (profiles, photos, ratings, comments),
  capacity bookings, shipments, and live geo-tracking of bookings/shipments.
- **Why one context**: shipments and warehouse bookings/live-location form one
  operational capability (move & store goods); splitting them creates a chatty pair.
  Internally keeps two modules (warehouse, logistics) — merge is *contextual*, not code.
- **D**: inside farm-kart-app → extraction candidate #2, driven by the write-heavy,
  bursty live-location stream (already half-separated: own PostgreSQL DB
  `farmkart_warehouse_app`).
- **API**: `/api/v1/warehouses/**`, `/api/v1/shipments/**`.
- **DB**: `warehouses`, `warehouse_bookings` (MySQL schema `fk_fulfillment`);
  `warehouse_photos/ratings/comments/booking_locations/booking_live` (PostgreSQL) —
  at extraction both move with the service; telemetry may later justify a time-series
  store (future ADR).
- **Pub**: `WAREHOUSE_BOOKED`, `WAREHOUSE_LIVE_LOCATION`, `SHIPMENT_CREATED`,
  `SHIPMENT_DELIVERED`; `WAREHOUSE_RELEASED`, `SHIPMENT_PICKED_UP` reserved.
- **Sub**: `ORDER_CONFIRMED` (future: auto-create shipment).
- **Ext**: geo utilities; maps providers (future).
- **Scaling**: live-location is the platform's highest-frequency write stream —
  partition by booking id, bulkhead its consumers, batch inserts; scale independently
  of commerce traffic post-extraction.
- **Failure**: telemetry loss is tolerable (last-known-location semantics); bookings are
  not — keep booking writes on the ACID path, telemetry on the fire-and-forget path.

## 9. Reporting

- **Responsibility**: cross-domain analytics/reports for ops and vendors.
- **D**: inside farm-kart-app; never a *sync* dependency for anyone.
- **API**: `/api/v1/reports/**` · **DB**: schema `fk_reporting` (its own read models).
- **Pub**: none · **Sub (target)**: order/payment/shipment/farmer events → projections.
  Today it reads shared-DB tables; after schema separation it consumes events or calls
  owning APIs — the *only* context whose current data access pattern must change in
  Stage 1 (verify during Phase 5 with a read-pattern inventory).
- **Scaling**: read replicas / projections; heavy queries never on the primary.
- **Failure**: stale dashboards acceptable; rebuild projections from topics.

## 10. AI Advisory

- **Responsibility**: crop recommendation & demand forecast endpoints, advisory logs.
- **D**: inside farm-kart-app · **API**: `/api/v1/ai-advisory/**` ·
  **DB**: `advisory_logs` (schema `fk_ai_advisory`).
- **Pub/Sub**: none today. · **Ext**: none today (model calls future).
- **Scaling/Failure**: stateless compute + log table; timeouts if external models arrive.

## 11. Agent  *(already a separate service — stays)*

- **Responsibility**: conversational LLM agent; executes read-mostly "tools" against
  platform APIs (farmer, catalog, logistics, market-price, advisory executors).
- **D**: separate (`agent`, port 8091) ✔ · **API**: `/api/v1/agent/**` ·
  **DB**: `farmkart_agent` (sessions, tasks) ✔.
- **Pub**: `AGENT_TASK_CREATED`/`AGENT_TASK_COMPLETED` reserved (not emitted yet).
- **Sub**: none.
- **Ext**: OpenAI (key via env); farm-kart-app REST (the platform's only
  service→service sync path).
- **Scaling**: stateless workers; concurrency bounded by LLM rate limits.
- **Failure**: **must** get Resilience4j timeouts/circuit breaker on app calls and LLM
  calls (audit G-09); degrade to "agent unavailable" without touching commerce. Tool
  calls carry the end-user JWT today; move to scoped service credentials at Stage 2
  (ADR-0007).

## 12. Notification  *(already a separate service — stays)*

- **Responsibility**: template-based SMS/push/email delivery driven by domain events;
  delivery log.
- **D**: separate (`notification`, port 8087) ✔ · **API**: `/api/v1/notifications/**` ·
  **DB**: `farmkart_notification` incl. `processed_events` ✔.
- **Pub**: none (`NOTIFICATION_TRIGGERED` is its *inbound* command topic).
- **Sub**: `NOTIFICATION_TRIGGERED`, `USER_REGISTERED`, `FARMER_CREATED`,
  `FARMER_VERIFIED`, `ORDER_CREATED`, `PAYMENT_SUCCESS`, `SHIPMENT_DELIVERED`,
  `WAREHOUSE_BOOKED`, `WAREHOUSE_LIVE_LOCATION` — all idempotent via durable guard ✔.
- **Ext**: SMS gateway (Fast2SMS/console) — `SmsGateway` ownership moves here from
  starter-common (Phase 3).
- **Scaling**: Kafka consumer-group parallelism (partition-bound); provider rate limits
  enforced locally.
- **Failure**: retries + DLT per topic; notification loss must never block or roll back
  a business flow (already structurally true).

## 13. Admin & Audit

- **Responsibility**: platform administration endpoints and the event-fed audit trail
  (`PlatformAuditConsumer`, 9 topics, durable dedupe).
- **D**: inside farm-kart-app · **API**: `/api/v1/admin/**` ·
  **DB**: audit/admin tables incl. `processed_events` (schema `fk_admin`).
- **Pub**: `AUDIT_LOG_CREATED` reserved · **Sub**: user/farmer/buyer/order/payment/
  warehouse/shipment events ✔.
- **Scaling/Failure**: append-only consumer; lag is acceptable, loss is not (DLT).

## 14. Framework  *(supporting — not a service)*

- **Responsibility**: metadata-driven model/view/grid engine (`fk_models`, `fk_views`,
  `fk_view_fields`) used by admin-style UIs.
- **D**: library inside farm-kart-app + its own PostgreSQL DB ✔ ·
  **API**: `/api/v1/framework/**` (MASTER_ADMIN only).
- **Pub/Sub**: none. Stays a library; promoting it to a service would put a SPOF in
  front of every grid render.

## 15. Platform edge (gateway + discovery)

- **Responsibility**: single entry (`/farm-kart`, `/notification-service`,
  `/agent-service` → future `/catalog`, `/fulfillment`), edge authn (JWT verify),
  rate limiting, CORS allow-list, per-route timeouts; Eureka for instance discovery.
- **D**: gateway ×2 behind LB (Stage 1); discovery-locator **disabled**; static-routing
  profile kept as the Eureka escape hatch.
- **Failure**: gateway is the only component whose outage downs everything → first
  component to replicate.

---

## Evaluated and rejected as services (summary — rationale in ADR-0003)

| Requested area | Verdict |
|---|---|
| User management | Same transactional unit as Identity & Access |
| Inventory | Capability of Catalog/Ordering (`stock` + reservations); no allocation domain exists |
| Pricing | No pricing engine exists; attribute on listings; revisit for dynamic pricing |
| Search | Private capability (ES projection) of Catalog |
| Per-module services (farmer-service, buyer-service, …) | No scaling/failure/deployment evidence; would multiply the HA gap |
