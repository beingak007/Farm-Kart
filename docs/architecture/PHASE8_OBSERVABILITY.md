# Phase 8 — Observability (Implementation Record)

> 2026-12-22. What changed and why. Conventions: `OBSERVABILITY.md`. Decision:
> ADR-0009.

## A. Starting point (verified)

- Correlation existed for HTTP only: gateway `RequestIdGatewayFilter` +
  servlet `RequestIdFilter` (MDC `requestId`); Phase 6 already shipped the
  `fk-correlation-id` Kafka header — but no consumer restored it, so consumer
  logs were uncorrelated.
- Health probes on all five deployables (Phase 7); no metrics endpoints, no
  tracing, plain-text logs everywhere, no dashboards or alerts.
- The outbox, DLTs and breakers — the components that fail quietly — had no
  visibility at all.

## B. Changes

| # | Change | Where |
|---|---|---|
| 1 | ECS JSON logging in prod profiles (Boot-native `logging.structured`) | all five `application-prod.yml` |
| 2 | Kafka consumer correlation: `KafkaCorrelationMdcInterceptor` applied to every listener container factory via a `BeanPostProcessor` (Boot's factory kept intact) | starter-common (`FkKafkaAutoConfiguration`) |
| 3 | Micrometer Tracing + OTel OTLP (off by default: `TRACING_ENABLED`, `TRACING_SAMPLING`, `OTLP_ENDPOINT`); Kafka template/listener observations enabled | common-rest + gateway poms; service ymls |
| 4 | Prometheus endpoint on all five services (`micrometer-registry-prometheus`), `application` metrics tag | common-rest/gateway/discovery poms; ymls |
| 5 | Named Hikari pools: `farmkart-mysql`, `framework-postgres`, `warehouse-postgres`, `notification-mysql`, `agent-mysql` | service ymls |
| 6 | `OutboxMetrics`: `farmkart_outbox_pending` / `farmkart_outbox_parked` gauges (indexed COUNTs, `-1` on query failure) | starter-common outbox auto-config |
| 7 | Agent breakers moved into a `CircuitBreakerRegistry` + `TaggedCircuitBreakerMetrics` (`resilience4j-micrometer`) | `AgentHttpConfig` |
| 8 | Dev observability stack: Prometheus (+ baseline alert rules), Grafana (provisioned datasources), Jaeger (OTLP 4318) | `infra/observability/` |
| 9 | Tests: interceptor MDC set/clear/absent-header; outbox gauges report counts and `-1` on DB failure | starter-common tests |

## C. Deliberate choices

- **Tracing export opt-in**: a mandatory collector would violate the
  no-unneeded-infra rule; the capability (instrumentation + propagation) ships,
  the backend is per-environment.
- **No logstash-encoder/logback XML**: Boot 3.5's native structured logging
  covers ECS with zero dependencies.
- **No hand-maintained Grafana JSON**: provisioned datasources + documented
  dashboard IDs and PromQL beat a 2,000-line JSON artifact nobody reviews.
- **Boot's `ContainerCustomizer` hook does not exist in 3.5** (checked the
  jar): the interceptor is applied by a small factory post-processor instead.

## D. Verification

- `./mvnw clean install`: BUILD SUCCESS; starter-common 12/12 tests green
  (4 new), ArchUnit 10/10, agent tests green.
- Not verifiable without running infra: actual scrape, Jaeger ingest, alert
  firing — the dev compose in `infra/observability/` is the manual smoke path;
  CI-able checks belong to Phase 10's integration strategy.
