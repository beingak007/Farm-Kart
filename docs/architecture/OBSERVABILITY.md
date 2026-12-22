# FARMKART — Observability Reference

> Phase 8 — 2026-12-22. Logging, correlation, tracing, metrics and alerting
> conventions for every service. Decision record: ADR-0009. Dev stack and
> dashboard/alert starting points: `infra/observability/README.md`.

## 1. Logging conventions

- **Prod**: structured JSON to stdout, Elastic Common Schema —
  `logging.structured.format.console: ecs` in every `application-prod.yml`.
  MDC fields (and `traceId`/`spanId` when tracing is on) are emitted as JSON
  fields; no log collector config has to parse layouts.
- **Dev**: Boot's human-readable default.
- Levels: `INFO` is the production floor. `WARN` = degraded but handling it
  (retry, fallback, parked row). `ERROR` = someone may need to act; always
  include the exception. No business-as-usual `ERROR`s.
- Never log credentials, tokens, OTPs or full payloads containing personal
  data (enforcement sweep in Phase 9); log ids, not objects.

## 2. Correlation (one id across the platform)

| Hop | Mechanism |
|---|---|
| Client → gateway | `X-Request-Id` accepted or generated (`RequestIdGatewayFilter`) |
| Gateway → service | header forwarded; `RequestIdFilter` puts it in MDC (`requestId`) and echoes it in the response |
| Service → Kafka | `DomainEventPublisher`/outbox stores it; relay sends `fk-correlation-id` header |
| Kafka → consumer | `KafkaCorrelationMdcInterceptor` restores it into MDC for each record |

So a user action is greppable end-to-end by one `requestId` — through the
gateway, the owning service, the outbox row and every consumer's logs.

## 3. Distributed tracing (OpenTelemetry)

Micrometer Tracing + OTel bridge in all HTTP services and the gateway; W3C
`traceparent` propagates over HTTP (builder-built clients) and Kafka
(`spring.kafka.template/listener.observation-enabled: true`).

- **Off by default** (`TRACING_ENABLED=false`): no collector is part of the
  required deployment model. Enable per environment with a reachable OTLP
  endpoint (`OTLP_ENDPOINT`, default Jaeger-style `localhost:4318`).
- Head sampling `TRACING_SAMPLING` (default 0.10).
- `requestId` stays the support-facing id; traces are the engineering view.

## 4. Metrics (Prometheus)

Every service exposes `/actuator/prometheus` (behind its own port, not routed
through the gateway, except health/info). All metrics carry the
`application` tag (`management.metrics.tags.application`).

| Concern | Metrics (selection) |
|---|---|
| HTTP | `http_server_requests_seconds_*` (rate, errors, p95) |
| JVM | `jvm_*` via Micrometer defaults |
| **DB pools** | `hikaricp_connections_*` — pools are named: `farmkart-mysql`, `framework-postgres`, `warehouse-postgres`, `notification-mysql`, `agent-mysql` |
| **Kafka** | `kafka_producer_*`, `kafka_consumer_*` (client metrics; DLT inflow via `kafka_producer_topic_record_send_total{topic=~".*\\.DLT"}`) |
| **Outbox** | `farmkart_outbox_pending`, `farmkart_outbox_parked` (custom gauges, `OutboxMetrics`) |
| Resilience | `resilience4j_circuitbreaker_*` — gateway route breakers and the agent's `farm-kart-api` / `llm-provider` breakers |
| Cache | `cache_*` (Redis cache manager) |

APM = these metrics + traces; no vendor agent is part of the platform.

## 5. Health

Liveness/readiness probes on all five services
(`/actuator/health/{liveness,readiness}`), routed through the gateway only for
`health`/`info`. Readiness deliberately excludes external dependencies
(Kafka/Redis outages degrade features; they must not evict instances).

## 6. Alerting baseline

Shipped in `infra/observability/prometheus/alerts.yml`: outbox backlog > 500
(5 m), parked rows > 0, DLT inflow, breaker open ≥ 2 m, scrape down ≥ 2 m,
HTTP 5xx > 5 %, Hikari pool starvation. Thresholds are starting points, tuned
once real traffic exists.

## 7. Rules for new code

1. Don't create loggers with ad-hoc formats or print to stdout directly;
   SLF4J only.
2. Anything asynchronous must carry correlation: HTTP → header, Kafka →
   `fk-correlation-id` (free if you publish via `DomainEventPublisher`).
3. New pools, caches, breakers and consumers must be named (metrics tags come
   from the name).
4. A new "work queue" (like the outbox) ships a backlog gauge and an alert
   rule in the same change.
