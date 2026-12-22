# ADR-0008 — Platform infrastructure baseline: config, discovery, resilience, rate limiting, lifecycle

- **Status**: Accepted — implemented in Phase 7
- **Date**: 2026-12-22

## Context

Phase 7 evaluated the platform capabilities the brief lists (gateway, auth,
configuration, discovery, Redis, Kafka, Elasticsearch, rate limiting, circuit
breakers, retries/timeouts, health checks, graceful shutdown) against the actual
deployment model: five deployables (farm-kart-app, notification, agent, api-gateway,
discovery) on one network, Redis and Kafka already present. Found gaps: every HTTP
client (gateway upstreams, agent tool calls, LLM, OAuth verification) ran with
**unbounded timeouts and no breaker**; the gateway's discovery locator auto-exposed
any Eureka-registered service, contradicting accepted ADR-0006 §5; no rate limiting;
no graceful shutdown. The guiding constraint: add no infrastructure the current
deployment model does not require.

## Decision

1. **Configuration stays profiles + environment variables** (12-factor). No Spring
   Cloud Config/Consul/Vault server now: five deployables do not justify another
   runtime SPOF, and every config value is already env-overridable. Secrets handling
   (beyond env vars) is Phase 9/11 scope (K8s secrets / SOPS at deploy time).
   Revisit when extracted services multiply or config must change without restarts.
2. **Eureka stays, the locator does not.** Discovery is load-bearing (every gateway
   route is `lb://`; `static-routing` profile covers Eureka-less local runs). The
   gateway's discovery locator is now **disabled** — only declared routes exist
   (ADR-0006 §5 enforced in config, not just on paper).
3. **Every sync edge gets timeouts + a breaker + a fallback** (Resilience4j, core
   library, programmatic — no AOP magic):
   - Gateway → services: `connect-timeout` 3 s, `response-timeout` 15 s, per-route
     `CircuitBreaker` filter falling back to a fast JSON 503 (`/gateway-fallback`);
     the Resilience4j time limiter is aligned to the response timeout (its 1 s
     default would cut legitimate calls).
   - Agent → farm-kart-app: one `FarmKartApiClient` doorway (connect 2 s / read 5 s,
     breaker `farm-kart-api`); the executors' existing "service unavailable" tool
     answers are the fallback.
   - Agent → LLM provider: connect 5 s / read 60 s (bounded, generation is slow),
     breaker `llm-provider`.
   - farm-kart-app → OAuth providers: connect 3 s / read 5 s; no breaker — low-volume,
     user-interactive, fails loud by design.
   - **Retries**: none added. Agent tool calls and gateway proxying are
     caller-retriable; Kafka consumers already retry (ADR-0004). Blind HTTP retries
     on non-idempotent routes are forbidden; idempotent-GET retry policies can be
     added per edge when evidence demands.
   - Guardrail: `new RestTemplate()` / `RestClient.create()` are ArchUnit-banned
     platform-wide — clients must come from a timeout-configured builder.
4. **Rate limiting at the gateway**, per client IP (`X-Forwarded-For`-aware
   `KeyResolver`), Redis token bucket (50 rps, burst 100, env-tunable) as a
   `default-filter`. Redis is already platform infrastructure, so this adds no new
   component; the limiter fails open if Redis is down. Per-user keys arrive with
   gateway identity in Phase 9.
5. **Graceful shutdown everywhere**: `server.shutdown: graceful` +
   `spring.lifecycle.timeout-per-shutdown-phase: 20s` in all five deployables —
   in-flight HTTP drains, Kafka listeners and the outbox relay stop cleanly before
   the JVM exits (the outbox guarantees any event rows not yet relayed are delivered
   after restart).
6. **Health checks**: liveness/readiness probes stay enabled on all five services
   (`/actuator/health/{liveness,readiness}`); readiness deliberately excludes
   external dependencies (Kafka/Redis blips must not evict otherwise-healthy
   instances; the outbox and caches degrade gracefully).
7. **Evaluated, unchanged**: Kafka messaging (Phase 6 backbone); Redis caching
   (`RedisConfig`, 30-min TTL, per-name caches — adequate); Elasticsearch (catalog
   search projection, rebuildable, managed by elasticsearch-manager); auth stays JWT
   at services (gateway identity and CORS hardening are ADR-0007/Phase 9).

## Consequences

- A hung backend now costs a bounded 15 s worst case at the gateway and seconds on
  the agent edges; repeated failures convert to instant 503s/fallbacks instead of
  thread exhaustion (closes gap G-07 and scalability bottleneck B-4's sync half).
- The gateway rejects abusive clients before they reach services; limits are
  per-instance-of-Redis global, consistent across gateway replicas.
- No new runtime infrastructure was introduced; the one new library is Resilience4j.
- Deliberate costs: breaker thresholds are static defaults until Phase 8 metrics
  justify tuning; IP-keyed rate limiting is coarse behind shared NATs.
