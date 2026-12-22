# FARMKART — Scalability & Availability Analysis

> Phase 1 audit — 2026-12-22. What limits scale today, what already permits it, and in
> which order the limits bite. Companion to `ARCHITECTURE_GAP_ANALYSIS.md`.

## 1. What already scales (keep these properties)

- **Stateless request handling**: JWT auth with no server sessions
  (`SessionCreationPolicy.STATELESS`), refresh tokens and OTP/rate-limit state in
  MySQL/Redis, revocation list in Redis — any number of app replicas can share them.
- **Externalized state**: cache, OTP, revocation → Redis; search → Elasticsearch;
  files → S3 presigned URLs (mid-migration from local `./uploads/sheets`, see §3.6).
- **Async fan-out**: notification and audit are Kafka consumers, not synchronous calls;
  consumer groups (`notification-service`, domain group) allow partition-parallel scaling.
- **Clean domain table ownership** in the shared DB — the data layer can be split
  without untangling cross-domain joins/FKs (none exist in migrations).
- **Health probes** (liveness/readiness) already exposed — replica orchestration can
  hook in without code changes.
- **Connection pools are deliberate** (Hikari sized per datasource; prod raises
  MySQL to 20, framework PG to 10).

## 2. Bottlenecks, in the order they will bite

### B-1. Deployment topology (bites first, at modest load)
One container per service on one host per environment; no replicas, no LB, no resource
limits (`docker/deploy/docker-compose.yml`). Vertical scaling only; host failure is a
full outage; deploys briefly stop the world per container.
**Verdict**: the platform's code is more scalable than its runtime. Fixing this does not
require microservice extraction — a replicated monolith behind a load balancer is step 1.

### B-2. The monolith as a shared fate domain
All ten domains share one JVM: heap, GC pauses, HTTP worker pool, Kafka consumer
threads, three datasources. A warehouse live-location burst or an ES-slow catalog query
competes directly with payment processing. Independent *scaling* (objective 2) is
impossible by construction; independent *failure* likewise (a fatal bug in any module
kills all domains).
**Watch items inside the JVM**: `@EnableAsync` with default executor (unbounded queue
semantics), no bulkheads, no timeouts on agent→app HTTP calls.

### B-3. Single-writer MySQL `farmkart`
One database instance absorbs every domain's writes. Shared Hikari pool (10 dev / 20
prod) is the first hard ceiling: ten domains × bursty traffic through ≤20 connections.
No read replicas, no per-domain quotas, one `flyway_schema_history` serializing schema
evolution. MySQL 8 single node = availability SPOF as well.
**Order of remediation**: (1) per-domain schema/Flyway separation (logical), (2) read
replicas for reporting/market-price reads, (3) physical split only for extracted services.

### B-4. Kafka as configured
Single KRaft broker (dev infra); topics created by script with unspecified partition
counts; producers publish inside DB transactions (no outbox → under load, the failure
mode is *silent event loss*, which looks like a scaling bug but is a correctness bug);
no DLQ → a poison message can stall a consumer group; notification/admin dedupe via
per-event DB insert (`processed_events`) — fine at current volume, a write-amplifier at
10× volume.

### B-5. Eureka + Gateway singletons
One discovery node, one gateway node. Gateway has no rate limiting, retries, or
circuit breaking — it will faithfully forward a stampede straight into the monolith.
Discovery-locator auto-routing also means any registered service instantly becomes
public attack surface (security + capacity risk).

### B-6. Residual local state in farm-kart-app
`farmkart.upload.dir: ./uploads/sheets` writes to the container filesystem; FARM-025
added S3 columns and the AWS SDK is wired, but if any code path still writes locally,
replica N cannot see replica M's files — **must be confirmed closed before replication**
(the one code-level blocker to horizontal scaling found in this audit).

### B-7. Observability can't support scaling decisions
No metrics, no tracing, no structured logs (gap G-08). "Extract by measured need"
(the correct strategy) is impossible without per-domain throughput/latency/error data.
This makes observability a *prerequisite* for the scalability roadmap, not a nice-to-have.

## 3. Failure-domain map (today)

| Failure | Blast radius |
|---|---|
| farm-kart-app crash | all domain APIs down (UI dead except login errors); notification/agent keep running but starve |
| MySQL `farmkart` down | all domain writes+reads down; notification/agent DBs unaffected |
| Redis down | OTP login, token revocation checks, caching degrade/fail across services |
| Kafka down | domain flows keep working (publish failures — currently unhandled), notifications/audit silently stop |
| Elasticsearch down | catalog search fails inside the monolith (no circuit breaker → thread pile-up risk) |
| Eureka down | existing routes keep working on cached registries; new instances invisible; `lb://` resolution degrades |
| Gateway down | every client entry point down (UI, MCP) |
| Deploy host down | entire environment down |

## 4. Capacity ceilings (estimates to validate with metrics)

1. **First ceiling**: Hikari pool (20) + single MySQL writer under mixed domain load.
2. **Second**: monolith JVM (GC + thread pools) under warehouse live-location +
   search traffic.
3. **Third**: single Kafka broker throughput / unpartitioned topics.
4. Gateway/Eureka singletons are availability ceilings more than throughput ceilings.

## 5. Scaling roadmap implied by this analysis (input to Phase 2/11)

1. **Make the monolith replicable** (close §B-6, externalize anything else found,
   add resource limits) → run N replicas behind an LB; replicate gateway; Eureka HA or
   static routing at the gateway (static-routing profile already exists).
2. **Instrument everything** (metrics/traces/logs) → get per-domain numbers.
3. **Protect the edges**: gateway rate limiting + timeouts, Resilience4j around ES,
   agent→app, SMS; Kafka error handling + DLT; outbox for publishers.
4. **Logical DB separation** (per-domain schema + Flyway history) and read replicas
   for read-heavy domains (reporting, market-price, catalog).
5. **Extract by evidence**: the first extraction candidates, *if numbers justify them*:
   - product-catalog + search (independent read-scaling, ES isolation),
   - warehouse/logistics live-location (write-heavy, bursty, geo),
   - order+payment (transactional core, benefits from isolation last, not first).
6. **Orchestration decision** (compose-HA vs Kubernetes) only after 1–4, when the number
   of replicated deployables makes manual compose management the actual pain point.
