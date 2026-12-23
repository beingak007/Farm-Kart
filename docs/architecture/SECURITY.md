# FARMKART — Security Reference

> Phase 9 — 2026-12-22. Authentication, authorization, secrets and the rules
> new code must follow. Decision record: ADR-0010.

## 1. Authentication

- **User auth** = JWT bearer tokens, HS256, issued only by farm-kart-app
  (`/api/v1/auth/*`: password login with BCrypt hashes, OTP login, Google
  OAuth). Access tokens live 15 minutes; refresh tokens are opaque UUIDs held
  server-side; logout revokes via the Redis-backed denylist
  (`FkTokenRevocationService`), checked on every request.
- Every servlet service validates tokens with the same shared key
  (`farmkart.jwt.secret` / env `JWT_SECRET`) through the auto-configured
  `JwtAuthenticationFilter` (common-rest). The gateway does **not** terminate
  auth: each service enforces its own, so a caller that bypasses the gateway
  gains nothing.
- OTP flow: `SecureRandom`, Redis TTL, send-rate limit, verify-attempt
  lockout. OTPs travel by SMS only — never in logs or responses.

## 2. Authorization (RBAC)

- Central path→role registry: `FkApiRoleRegistry` (starter-common), enforced
  by `FkRoleAuthorizationManager` on every request. `MASTER_ADMIN` bypasses;
  unlisted `/api/v1/**` paths require any authenticated role (deny-anonymous);
  public paths are an explicit allowlist (`/api/v1/auth/`, currencies).
- **Guest browsing** (storefront model): `GET`/`HEAD` on the explicit
  browse allowlist — `products`, `catalog`, `market-prices`, `framework`
  (view metadata) and `warehouses` (details only; booking is a write) —
  is served without login, like any e-commerce site.
  Login starts where action starts: orders, payments, yard requests and
  every write remain role-protected. Anonymous traffic is still
  rate-limited per IP at the edge.
- The registry is only authoritative because **every controller lives under
  `/api/v1`** — ArchUnit rule `controllersStayUnderTheVersionedApiPrefix`
  fails the build otherwise. Method-level `@PreAuthorize` is available
  (`@EnableMethodSecurity`) for finer checks inside a path.
- **Domain roles**: `FARMER` (farm side), `YARD_OWNER` (yard/mandi side) and
  `WAREHOUSE_OWNER` are first-class roles. `SELLER`/`VENDOR` (farm) and
  `DISTRIBUTOR` (yard) remain as legacy aliases with the same access, so
  existing accounts keep working. The UI mirrors this in one module
  (`farm-kart-ui/src/auth/roles.js`) — screens ask capability questions
  (`isFarmSide`, `isYardSide`, …) instead of hardcoding role arrays.

## 3. Service-to-service auth

- Agent → farm-kart-app runs **on behalf of the caller**: the agent forwards
  the user's bearer token (`BearerTokenForwardingInterceptor`, farm-kart
  client only), so farm-kart-app applies per-user RBAC to every tool call.
  The agent holds no credentials of its own.
- Kafka consumers trust the broker network (no per-message auth); broker
  TLS/SASL is an environment concern, configured via standard Spring env vars
  when the deployment has a secured cluster.
- User tokens never leave the platform: the LLM client has no forwarding
  interceptor, and adding one would be a review-blocking change.

## 4. Edge (gateway)

- Only declared routes exist (discovery locator off). `/actuator/**` of every
  service is blocked at the edge (404) except `health`/`info`; the gateway's
  own actuator moves to an internal management port in prod
  (`GATEWAY_MGMT_PORT`, default 8990).
- CORS is an explicit origin allowlist — dev defaults to localhost frontends,
  prod requires `CORS_ALLOWED_ORIGINS`. Never `*`.
- `SecureHeaders` default-filter stamps baseline response headers
  (X-Content-Type-Options, X-Frame-Options, HSTS, …).
- Per-IP rate limiting (Redis buckets). `X-Forwarded-For` is trusted only
  with `farmkart.gateway.trust-x-forwarded-for=true` — set it only behind a
  load balancer that writes the header.

## 5. Secrets and credentials

- **No secret has a usable default in prod.** The prod profiles resolve
  `JWT_SECRET`, `MYSQL_DATASOURCE_PASSWORD`, `POSTGRES_DATASOURCE_PASSWORD`,
  `WAREHOUSE_APP_DB_PASS`, `NOTIF_DB_PASS`, `AGENT_DB_PASS`,
  `OPENAI_API_KEY`, `CORS_ALLOWED_ORIGINS` from the environment with no
  fallback: a missing variable fails startup, loudly, instead of running on
  dev credentials.
- Dev defaults (local MySQL/Redis, the dev JWT key) live only in base
  `application.yml` and work only off the prod profile.
- CI enforcement: Gitleaks scans full history; GitHub push
  protection/dependabot are expected on (see `.github/workflows/security.yml`).

## 6. Error and information exposure

- Prod suppresses exception messages, binding errors and stack traces
  (`application-prod-common.yml`); Swagger/api-docs are disabled in prod.
- Logs never carry passwords, tokens, OTPs or full personal payloads — log
  ids. The one historical OTP log was removed in Phase 9.

## 7. Input validation

- Bean Validation on request DTOs (`@Valid` at controllers, constraints in
  client modules). Binding errors return the envelope without internals.

## 8. Dependency and code scanning (CI)

Already in place and kept: OWASP Dependency-Check per PR and weekly (fails on
CVSS ≥ 7, suppressions reviewed in-repo), GitHub dependency-review + license
gate, CodeQL SAST, Gitleaks secret scan.

## 9. Rules for new code

1. New endpoints go under `/api/v1` (build-enforced) and get a registry entry
   when their role set differs from "any authenticated user".
2. Never log a credential, token or OTP; never return exception internals.
3. New secrets follow the pattern: env-only in prod (no default), documented
   dev default in base yml, named in the deployment checklist.
4. Outbound calls carry the caller's token only to in-platform services —
   never to third parties.
