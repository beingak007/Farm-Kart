# ADR-0009 — Observability: ECS JSON logs, request-id correlation, OTel tracing (opt-in), Prometheus metrics

- **Status**: Accepted — implemented in Phase 8
- **Date**: 2026-12-22

## Context

Before Phase 8 the platform had HTTP-level correlation (gateway +
`RequestIdFilter`) and health probes, but: logs were unstructured text; the
correlation id died at the Kafka boundary (consumers logged without it); there
were no metrics endpoints, no tracing, no dashboards, no alerts; the outbox —
the component whose silent failure is costliest — was invisible. The Phase 7
constraint stands: no infrastructure the current deployment model doesn't
require.

## Decision

1. **Structured logging = Boot-native ECS JSON in prod** (`logging.structured.
   format.console: ecs`), human-readable in dev. No logstash-encoder or logback
   XML: zero new dependencies, MDC included automatically.
2. **Correlation = `requestId` end-to-end**, including Kafka: the publisher
   already sends `fk-correlation-id` (Phase 6); a `RecordInterceptor`
   (`KafkaCorrelationMdcInterceptor`, applied via a factory post-processor in
   starter-common) restores it into consumer MDC. One id joins gateway, service,
   outbox row and every consumer log line.
3. **Tracing = Micrometer Tracing + OTel bridge, exporting OTLP, off by
   default.** W3C propagation through HTTP and Kafka is wired
   (`observation-enabled: true`), sampling 10 %; `TRACING_ENABLED=true` +
   `OTLP_ENDPOINT` turn on export where a collector exists (dev stack ships
   Jaeger). Rationale: capability without a mandatory collector deployment.
4. **Metrics = Prometheus endpoint on every service** (micrometer-registry-
   prometheus; `application` tag everywhere). Named Hikari pools (one per
   datasource, five total) for pool monitoring; Kafka client metrics via Boot;
   custom gauges `farmkart_outbox_pending`/`farmkart_outbox_parked`
   (`OutboxMetrics`); agent breakers registered in a `CircuitBreakerRegistry`
   and published via `TaggedCircuitBreakerMetrics` (gateway breaker metrics
   come with the Spring Cloud starter).
5. **Dashboards/alerts as code-in-repo**: `infra/observability/` ships a dev
   compose (Prometheus, Grafana provisioned with datasources, Jaeger with OTLP
   ingest), scrape config, and baseline alert rules (outbox backlog/parked, DLT
   inflow, open breakers, scrape-down, 5xx rate, pool starvation). Grafana
   boards: import 4701 (JVM) / 11378 (Spring Boot) plus documented PromQL
   panels, rather than maintaining large hand-written JSON.
6. **APM**: metrics + traces + structured logs; no vendor APM agent.

## Consequences

- Closes gap G-09: a user action is traceable by one id across sync and async
  hops; event-backbone failures (outbox stuck, DLT filling, breaker open) are
  alertable instead of silent.
- Prod log pipelines consume ECS JSON without parsing config; dev logs stay
  readable.
- Costs: one COUNT query per outbox gauge per scrape (indexed); tracing adds
  nothing until enabled; `/actuator/prometheus` is exposed on service ports —
  acceptable while those ports are network-internal, revisited in Phase 9.
