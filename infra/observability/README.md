# FARMKART — Dev Observability Stack

Prometheus + Grafana + Jaeger for local development. Conventions and the full
architecture: `docs/architecture/OBSERVABILITY.md` (ADR-0009).

## Run

```bash
docker compose -f infra/observability/docker-compose.observability.yml up -d
```

| UI | URL | Notes |
|---|---|---|
| Prometheus | http://localhost:9090 | scrapes all five services (see `prometheus/prometheus.yml`); alert rules in `prometheus/alerts.yml` |
| Grafana | http://localhost:3000 | admin/admin (dev only); Prometheus + Jaeger datasources pre-provisioned |
| Jaeger | http://localhost:16686 | traces appear once a service runs with `TRACING_ENABLED=true` |

## Service knobs (all default-off/safe)

| Env var | Default | Effect |
|---|---|---|
| `TRACING_ENABLED` | `false` | export OTel traces (W3C propagation through HTTP + Kafka) |
| `TRACING_SAMPLING` | `0.10` | head sampling probability |
| `OTLP_ENDPOINT` | `http://localhost:4318/v1/traces` | OTLP/HTTP collector (the Jaeger container above) |

Metrics need no knob: every service always exposes
`…/actuator/prometheus` (farm-kart `:8080/farm-kart/…`, notification
`:8087/notification-service/…`, agent `:8091/agent-service/…`, gateway
`:8079/api-gateway/…`, discovery `:8084/actuator/prometheus`).

## Dashboards

Import into Grafana (the Prometheus datasource is pre-wired):

- **4701 — JVM (Micrometer)**: heap, GC, threads per service (`application` tag).
- **11378 — Spring Boot Statistics**: HTTP rates/latency, logback events.

Panels worth adding to a FARMKART overview (PromQL):

```promql
# Event backbone
farmkart_outbox_pending                                   # relay backlog (alert > 500)
farmkart_outbox_parked                                    # poison rows (alert > 0)
sum by (topic) (rate(kafka_producer_topic_record_send_total{topic=~".*\\.DLT"}[5m]))  # DLT inflow

# Kafka consumers
sum by (application) (rate(kafka_consumer_fetch_manager_records_consumed_total[5m]))

# DB pools (named: farmkart-mysql, framework-postgres, warehouse-postgres, …)
hikaricp_connections_active / hikaricp_connections_max
hikaricp_connections_pending

# Resilience
resilience4j_circuitbreaker_state{state="open"}

# HTTP
histogram_quantile(0.95, sum by (le, application) (rate(http_server_requests_seconds_bucket[5m])))
```

## Alerts

`prometheus/alerts.yml` ships baseline rules: outbox backlog/parked rows, DLT
inflow, open circuit breakers, scrape-down, 5xx rate > 5 %, exhausted Hikari
pools. Wire an Alertmanager (or Grafana alerting) before relying on them in a
shared environment; thresholds are starting points.
