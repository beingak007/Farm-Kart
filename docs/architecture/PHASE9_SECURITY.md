# Phase 9 — Security (Implementation Record)

> 2026-12-22. What was audited, what changed, what was deliberately kept.
> Conventions: `SECURITY.md`. Decision: ADR-0010.

## A. Evaluation per brief item

| Brief item | Audit result | Action |
|---|---|---|
| OAuth2 | Google OAuth login implemented (`OAuthService`, timeout-bounded verifier since Phase 7) | Kept |
| JWT | Shared HS256 issuer/validator (`FkJwtTokenService`), 15-min access tokens, server-side refresh, Redis revocation | Kept; **dev-key fallback closed in prod** |
| RBAC | Path→role registry + authorization manager, master-admin bypass, deny-anonymous on API paths | Kept; **made build-authoritative** (ArchUnit) + 13 new tests |
| Service-to-service auth | Agent called farm-kart-app with **no credentials** | **On-behalf-of token forwarding** added |
| Secrets management | Dev defaults were live fallbacks in prod (JWT key everywhere but farm-kart-app; all DB passwords) | **Fail-fast env-only prod secrets** |
| API authorization | Registry covers all `/api/v1` paths; unlisted → any authenticated role | Kept; controller-prefix rule guards it |
| Input validation | `@Valid` + Bean Validation constraints across controllers/DTOs | Kept (evaluated) |
| Rate limiting | Per-IP Redis limiter at the edge (Phase 7) | Kept; **XFF trust now opt-in** (spoof fix) |
| Sensitive data logging | Password-reset **OTP logged at INFO** | **Removed**; convention written down |
| DB credentials | `farmkart`/`root` defaults usable in prod | **Prod requires env, no default** |
| Dependency vulnerability scanning | OWASP per-PR + weekly, dependency-review, CodeQL, Gitleaks already in CI | Kept (evaluated — nothing to add) |

## B. Changes

| # | Change | Where |
|---|---|---|
| 1 | OTP value removed from the no-mobile log branch | `AuthService` |
| 2 | `BearerTokenForwardingInterceptor` on the farm-kart client only (never the LLM client); agent tool calls now authorized per user | agent `http` package, `AgentHttpConfig` |
| 3 | Prod fail-fast secrets: `JWT_SECRET` (notification, agent — farm-kart-app already had it), `MYSQL_DATASOURCE_PASSWORD`, `POSTGRES_DATASOURCE_PASSWORD`, `WAREHOUSE_APP_DB_PASS`, `NOTIF_DB_PASS`, `AGENT_DB_PASS` | three `application-prod.yml` |
| 4 | Edge: actuator-block routes → `/gateway-denied` (404, existence not confirmed); health/info/docs routes unchanged | gateway yml + `GatewayFallbackController` |
| 5 | Gateway's own actuator on internal `GATEWAY_MGMT_PORT:8990` in prod, serving health/info/prometheus | gateway `application-prod.yml` |
| 6 | CORS: wildcard replaced with env-driven allowlist (`GATEWAY_ALLOWED_ORIGINS`, localhost defaults); explicit method list | gateway `application.yml` |
| 7 | `SecureHeaders` default-filter (nosniff, frame-deny, HSTS, …) | gateway `application.yml` |
| 8 | `ipKeyResolver` trusts `X-Forwarded-For` only when `farmkart.gateway.trust-x-forwarded-for=true` | `GatewayResilienceConfig` |
| 9 | Prod actuator exposure: `health,info,prometheus` (restores ADR-0009 scrape in prod; safe now that the edge blocks actuator) | `application-prod-common.yml` |
| 10 | ArchUnit rule 11: `controllersStayUnderTheVersionedApiPrefix` | architecture-tests |
| 11 | Tests: `FkApiRoleRegistryTest` (6), `FkRoleAuthorizationManagerTest` (7, incl. anonymous-token denial), `BearerTokenForwardingInterceptorTest` (3, incl. non-Bearer schemes never forwarded) | starter-common, common-rest (+test dep), agent |

## C. Deliberate non-changes

- **No gateway-terminated auth**: services keep enforcing their own JWT, so a
  bypassed gateway grants nothing.
- **No machine credentials / mTLS**: every internal call today acts for a
  user; on-behalf-of covers it without new key material to rotate. Revisit
  when a userless call path appears.
- **No vault product**: "env provides secrets" is the contract; the secret
  store behind it is a Phase 11 deployment concern.
- **HS256 shared key kept** (vs RS256/JWKS): one issuer, two validators,
  rotation by coordinated redeploy is acceptable at this scale; noted as the
  upgrade path if validators multiply.
- **Dev defaults kept in base yml** (local MySQL/Redis, dev JWT key): dev
  ergonomics are unchanged; prod is where fail-fast applies.

## D. Verification

- `./mvnw clean install`: BUILD SUCCESS.
- New tests green: 6 + 7 + 3; ArchUnit 11/11 (new controller-prefix rule
  passes against all three servlet apps).
- Not machine-verifiable here: prod env-var completeness (fails fast at
  startup by design), gateway route behavior end-to-end (needs a running
  stack; covered by the Phase 10 testing strategy).
