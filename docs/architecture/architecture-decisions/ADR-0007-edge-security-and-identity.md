# ADR-0007 — Edge security, authorization ownership, and service identity

- **Status**: Proposed
- **Date**: 2026-12-22

## Context

Audit G-07: the gateway does no authentication, CORS is `allowedOrigins: "*"`, the
discovery locator auto-exposes any registered service; authorization for every domain
is hard-coded in starter-common's `FkApiRoleRegistry` (path-prefix rules); the JWT
filter swallows parse errors silently; agent calls the app with user tokens or none;
secrets live in `.env` files on hosts. Solid foundations exist: stateless JWT, refresh
rotation, Redis revocation, OTP rate limiting, BCrypt.

## Decision

1. **Edge (gateway)**: verify JWT signature/expiry/revocation for all non-public
   routes; enforce rate limits (Redis-backed) and a CORS allow-list from configuration;
   per-route timeouts; discovery-locator disabled. Public paths (`/api/v1/auth/**`,
   docs, health) are an explicit allow-list.
2. **Defense in depth**: services keep validating JWTs (gateway compromise ≠ platform
   compromise), but **authorization rules move to the owning context** — method-level
   security (`@PreAuthorize` with role constants) or per-service route config replaces
   the central path registry; starter-common keeps only mechanisms (token parsing,
   principal), never rules.
3. **JWT failures are observable**: parse/revocation failures increment metrics and log
   at WARN with reason (no token contents); no more silent `catch (Exception ignored)`.
4. **Redis failure policy**: revocation check fail-**closed** for privileged roles
   (MASTER_ADMIN/ADMIN), fail-**open** for ≤15-min user access tokens (bounded
   exposure), with an alert either way. OTP issuance fail-closed.
5. **Service identity (at first extraction)**: internal calls (agent → services,
   service → service) authenticate with client-credential tokens issued by Identity &
   Access, scoped per tool/operation; user context travels as a separate claim set —
   user tokens are no longer the transport for machine calls.
6. **Secrets**: no secret defaults in any profile that can reach production (the dev
   JWT fallback stays dev-only and is renamed to make leakage obvious); deploy-host
   `.env` is replaced by the platform's secret store when the Stage 2 deployment
   decision lands; CI's existing Gitleaks/OWASP gates stay mandatory.

## Consequences

- The edge stops being a pure pass-through; clients see 401/429 at the gateway instead
  of deep in the app.
- Moving authz rules to contexts is a Phase 3/9 refactor touching every controller —
  scheduled, with the central registry kept as a temporary double-check during
  migration.
- Fail-closed revocation for admins trades a rare lockout for a smaller blast radius.
