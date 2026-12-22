# ADR-0010 — Security: service-enforced JWT RBAC, on-behalf-of agent calls, fail-fast secrets, hardened edge

- **Status**: Accepted — implemented in Phase 9
- **Date**: 2026-12-22

## Context

The platform already had a real security core before Phase 9: JWT auth with a
shared validation library (`JwtAuthenticationFilter` +
`FkRoleAuthorizationManager` + path→role registry) auto-configured into every
servlet service, BCrypt password hashes, a hardened OTP flow (SecureRandom,
rate limits, lockout), Redis-backed token revocation, Google OAuth login, prod
error/Swagger suppression, and a strong CI scanning pipeline (Gitleaks, CodeQL,
dependency-review, OWASP per-PR and weekly). The Phase 9 audit therefore
focused on the seams, and found six real gaps:

1. The **dev JWT signing key was a live fallback everywhere**, and only
   farm-kart-app's prod profile required `JWT_SECRET` — notification and agent
   would have validated with the publicly-visible dev key in prod (and
   therefore rejected every real token: a security hole that was also an
   outage waiting to happen).
2. **DB passwords defaulted to dev values in prod** — a missing env var meant
   silently connecting as `farmkart`/`root`.
3. A **password-reset OTP was logged at INFO** when the user had no mobile.
4. The **agent called farm-kart-app with no credentials** — its tool calls
   only worked if the target paths were unprotected; there was no
   service-to-service auth model.
5. The **gateway's catch-all routes forwarded `/actuator/**`** to the edge,
   its own actuator (including the `gateway` routes endpoint) sat on the
   public port, CORS was `*` in the default profile, and the rate limiter
   trusted a spoofable `X-Forwarded-For` unconditionally.
6. Nothing stopped a future controller from mapping **outside `/api/v1`**,
   silently bypassing the path-based role registry.

## Decision

1. **Auth stays service-enforced, not gateway-terminated.** Every service
   validates the JWT itself; the gateway adds edge concerns only (rate limit,
   CORS, headers, routing). Rationale: a bypassed or misconfigured gateway
   must not grant access, and intra-platform calls get the same enforcement.
2. **Service-to-service = on-behalf-of.** The agent forwards the caller's
   bearer token to farm-kart-app (`BearerTokenForwardingInterceptor`, farm-kart
   client only — never the LLM client). No service accounts or long-lived
   machine credentials are introduced while every internal call acts for a
   user; a dedicated workload-identity scheme (mTLS/client-credentials) is
   deliberately deferred until a call path exists that acts for no user.
3. **Secrets are env-only in prod, fail-fast.** Prod profiles reference
   `${JWT_SECRET}`, `${..._PASSWORD}`/`${..._DB_PASS}` with no default; dev
   defaults stay in base yml only. No vault product is added: the contract is
   "the environment provides secrets", which any secret manager can satisfy
   (K8s secrets/ESO land with Phase 11).
4. **Edge hardening:** actuator-blocking routes (404 via `/gateway-denied`) for
   every service prefix; the gateway's own management moves to an internal
   port in prod (`GATEWAY_MGMT_PORT:8990`, serving health/info/prometheus);
   CORS becomes an explicit allowlist in every profile; `SecureHeaders`
   default-filter; `X-Forwarded-For` trust is opt-in
   (`farmkart.gateway.trust-x-forwarded-for`, default false).
5. **RBAC registry made build-authoritative:** new ArchUnit rule
   `controllersStayUnderTheVersionedApiPrefix` — every `@RestController` must
   map under `/api/v1`, the only namespace the registry authorizes.
6. **Sensitive-data logging:** the OTP log line is gone; the no-log rule is
   written into SECURITY.md conventions (enforced by review + Gitleaks, since
   log content is not statically provable).
7. **Kept as-is (evaluated):** OAuth2 login flow, BCrypt, OTP throttling,
   revocation denylist, `@Valid` input validation, prod error suppression,
   the whole CI scanning pipeline, per-IP rate limiting from Phase 7.

## Consequences

- Prod cannot start on dev credentials or the dev signing key —
  misconfiguration becomes a startup failure instead of a silent hole; the
  deployment checklist gains six required env vars (documented in
  SECURITY.md §5).
- Agent tool calls are now authorized per user by farm-kart-app; a user can
  only reach, through the agent, what they could reach directly.
- Management endpoints are unreachable from outside: metrics/health scraping
  happens on internal ports only.
- Trade-offs accepted: a shared HS256 key across services (asymmetric
  RS256/JWKS deferred — one issuer, few validators, rotation by env redeploy);
  rate limiting keys on remote address by default, which buckets clients
  behind a shared NAT together until `trust-x-forwarded-for` is enabled behind
  a real LB.
