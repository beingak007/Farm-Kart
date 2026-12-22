# Phase 7 — Platform Infrastructure (Implementation Record)

> 2026-12-22. Evaluation of every platform capability in the brief, what changed,
> and what was deliberately left alone. Decisions: ADR-0008 (new), ADR-0006 §1/§5
> (now implemented).

## A. Evaluation per capability

| Capability | Verdict | Action |
|---|---|---|
| API gateway | Present (Spring Cloud Gateway, declared routes) but **no timeouts, no breakers, no rate limit, locator auto-exposing services** | Hardened (below) |
| Authentication/authorization | JWT at services works; gateway is pass-through, CORS `*` | **Deferred to Phase 9** (ADR-0007) — security phase, not infra |
| Centralized configuration | Profiles + env vars, fully overridable | **Kept**; no config server for 5 deployables (ADR-0008 §1) |
| Service discovery | Eureka; all gateway routes `lb://`; `static-routing` profile for Eureka-less runs | **Kept, load-bearing**; locator disabled per ADR-0006 §5 |
| Redis caching | `RedisConfig`, GenericJackson serializer, 30-min TTL | Adequate — unchanged; now also backs gateway rate limiting |
| Kafka messaging | Outbox + DLT + idempotency (Phase 6) | Unchanged |
| Elasticsearch | Catalog search projection, rebuildable from MySQL | Unchanged; index lifecycle doc stays with elasticsearch-manager |
| Rate limiting | None | **Added** at gateway (Redis token bucket per client IP) |
| Circuit breakers | None | **Added**: gateway per-route filters + agent edges (Resilience4j) |
| Retry/timeout policies | **No HTTP client had any timeout** (gateway, 5 agent tool executors, LLM, OAuth) | **Fixed everywhere**; no blind HTTP retries added (ADR-0008 §3) |
| Health checks | Liveness/readiness probes already on all 5 services | Convention documented (readiness excludes external deps) |
| Graceful shutdown | None | **Added** to all 5 deployables (20 s drain) |

## B. Changes

| # | Change | Where |
|---|---|---|
| 1 | Gateway: `connect-timeout` 3 s / `response-timeout` 15 s; discovery locator **off**; Redis `RequestRateLimiter` default-filter (50 rps / burst 100 per IP, env-tunable, fails open); `CircuitBreaker` filter on the three service routes → `forward:/gateway-fallback` (fast JSON 503); graceful shutdown | `api-gateway-rest` yml |
| 2 | `GatewayResilienceConfig`: breaker defaults (window 20, 50 %, 10 s open) + time limiter aligned to the 15 s response timeout (Spring Cloud's default 1 s would break every slow call); `ipKeyResolver` (X-Forwarded-For aware). `GatewayFallbackController` | `api-gateway-rest` |
| 3 | Agent: `AgentHttpConfig` (farm-kart client 2 s/5 s, LLM client 5 s/60 s, two breakers) + `FarmKartApiClient` single doorway; all 5 tool executors and `OpenAiLlmClient` refactored off ad-hoc `new RestTemplate()` | `agent-services` (new `service.http` package) |
| 4 | `OAuthService`: `RestClient.create()` → builder with 3 s/5 s timeouts | farm-kart-app services |
| 5 | Graceful shutdown (`server.shutdown: graceful`, 20 s lifecycle timeout) | all five application.yml |
| 6 | ArchUnit rule #10: `new RestTemplate()` and `RestClient.create()` banned platform-wide | `architecture-tests` |
| 7 | `FarmKartApiClientTest`: breaker opens after window failures and fails fast without touching the backend | `agent-services` tests |
| 8 | Deps: `resilience4j-circuitbreaker` 2.3.0 (managed in parent); gateway gains `spring-cloud-starter-circuitbreaker-reactor-resilience4j` + `spring-boot-starter-data-redis-reactive` | poms |

## C. Deliberate non-changes

- **No config server / Vault / Consul** — unneeded for the current deployment model
  (the brief's own constraint); recorded with revisit triggers in ADR-0008.
- **No HTTP retries** — consumers/callers retry where safe; blind retries on
  non-idempotent routes are worse than failing. Kafka already retries (Phase 6).
- **No gateway auth/CORS change** — ADR-0007 scope, Phase 9.
- **`static-routing` profile routes carry no breaker filters** — local/dev
  convenience path; the resilience posture is defined by the default profile.
- **Breaker/limit thresholds are defaults, not tuned** — tuning needs the Phase 8
  metrics; values are env-overridable meanwhile.

## D. Verification

- `./mvnw clean install` (Java 21 / Maven 3.9.9): BUILD SUCCESS.
- `FarmKartApiClientTest` 2/2 green; `ArchitectureRulesTest` 10/10 green (new
  HTTP-client rule enforced — the five executors' old `new RestTemplate()` pattern
  no longer compiles into the codebase unnoticed).
- Not verified here (needs running infra): gateway rate-limit behaviour against a
  live Redis and breaker trip against a stopped backend — listed for the Phase 10
  test strategy (integration suite) and manual smoke steps in the README run-book.
