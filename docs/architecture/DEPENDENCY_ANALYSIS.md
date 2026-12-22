# FARMKART — Maven Dependency Analysis

> Phase 1 audit — 2026-12-22. Extracted from all 73 `pom.xml` files in the
> `microservices_platform/` reactor and verified against Java imports.

## 1. Reactor overview

- Parent: `com.farmkart:farm-kart-parent:0.0.1-SNAPSHOT` ← `spring-boot-starter-parent:3.5.16`
- BOM imports: Spring Cloud `2025.0.3`, AWS SDK v2 `2.28.29`
- All internal artifacts version-managed in the parent `dependencyManagement`
  (single-version policy via `${project.version}` — no version drift possible).
- Pinned libraries: jjwt 0.13.0, springdoc 2.6.0, swagger-annotations 2.2.52.
- **No circular dependencies** — the graph below is a strict DAG (verified by POM
  extraction; the reactor also could not build otherwise).

## 2. Dependency graph (internal artifacts only)

```
                         ┌────────────────┐
                         │ starter-common │   (foundation; depends on nothing internal)
                         └───────┬────────┘
                ┌────────────────┼──────────────────────┐
                ▼                ▼                      ▼
         ┌────────────┐   {domain}-client        framework-client
         │ common-rest│         │                      │
         └─────┬──────┘   {domain}-repository    framework-repository
               │                │                      │
               │          {domain}-services      framework-services
               │                │
               └──────────► {domain}-rest
                                │
      ┌─────────────────────────┴──────────────────────────────────┐
      ▼                                                            │
farm-kart-app-rest ──► farm-kart-app-services ──► farm-kart-app-repository ──► farm-kart-app-client
      │                        │
      │                        └──► framework-services
      │
      └──► common-rest, framework-repository,
           farmer-rest, buyer-rest, logistics-rest, warehouse-rest,
           market-price-rest, admin-rest, product-catalog-rest,
           reporting-rest, ai-advisory-rest          ◄── THE AGGREGATION HUB

notification-rest ──► notification-services ──► notification-repository ──► notification-client
agent-rest        ──► agent-services        ──► agent-repository        ──► agent-client
api-gateway-rest      (no internal deps)
discovery-service-rest (no internal deps)
```

Per-domain pattern (identical for farmer, buyer, logistics, warehouse, market-price,
admin, product-catalog, reporting, ai-advisory, notification, agent):

| Module | Internal dependencies |
|---|---|
| `{d}-client` | `starter-common` |
| `{d}-repository` | `{d}-client` |
| `{d}-services` | `{d}-repository`, `starter-common` |
| `{d}-rest` | `{d}-services`, `common-rest` |

## 3. Rules observed vs violated

**Holding today (verified, not just intended):**

- Platform libraries (`starter-common`, `common-rest`) depend on **no** business module. ✔
- No business module depends on another business module's internals — zero
  `import com.farmkart.{otherdomain}.*` across all domain source trees. ✔
- Layer direction is uniform: rest → services → repository → client. ✔
- Version management is centralized; child POMs declare no versions for internal or
  managed artifacts. ✔

**Violations / structural debt:**

1. **`farm-kart-app-rest` is a dependency hub** — it depends on nine domain `-rest`
   modules plus `framework-repository`. This is the deliberate monolith aggregation
   point, but it means: any domain change invalidates the app build; the app's Spring
   context wires all controllers/entities/repos together; and a `-rest` module cannot
   exist in two apps with different security/config assumptions.
2. **`{d}-client` modules depend on `starter-common`** — "contract" JARs drag in the
   full shared library (and transitively its Spring/Kafka/Redis/JWT surface). Client
   modules meant for consumers should be dependency-light (DTOs + enums only).
3. **`farm-kart-app-rest` depends on `framework-repository` directly**, skipping the
   service layer — a layering shortcut (needed for datasource config import, but it
   makes the repository layer part of the app's public wiring).
4. **Knowledge inversion in starter-common** (not a Maven edge, but a logical one):
   `FkApiRoleRegistry` enumerates every domain's URL space, and all 14 domain event
   records live there. Maven says "platform → no business dependency"; the *content*
   says otherwise. This is the edge most likely to rot.

## 4. Shared library audit

### starter-common (the de-facto platform kernel)

| Concern | Belongs in a platform lib? |
|---|---|
| `ApiResponse`/`ApiError` envelope, error codes | ✔ yes |
| Kafka auto-config, `DomainEventPublisher`, consumer config | ✔ yes |
| Redis cache config, cache names | ✔ yes (names arguably per-service) |
| JWT token service, revocation (Redis), security principal | ✔ yes |
| Flyway defaults | ✔ yes |
| `RequestContext` / MDC keys | ✔ yes |
| **All 14 domain event records + `FkTopics`** | ✖ business contracts — should be a separate `contracts`/per-domain events module |
| **`FkApiRoleRegistry` (path→role rules for every domain)** | ✖ business authorization — belongs to the services (or policy config), not the lib |
| `UserRoleEnum`, currency constants/enums | ◐ borderline — platform-wide vocabulary, acceptable short-term |
| `SmsGateway` | ◐ belongs to notification once extracted |
| `GeoDistanceUtil` | ◐ utility; harmless |
| In-memory `EventProcessingGuard` (dev-only) | ✖ misleading — durable guard is what services actually use |

### common-rest

Clean and cohesive: security filter chain, JWT filter, role authorization manager,
global exception handler, response advice, request-id filter, auto-configuration
imports. Depends only on starter-common. ✔

### Duplication found

- `DurableEventGuard` copy-pasted in `notification-services` and `admin-services`
  (same name, same processed-events pattern, two implementations to keep in sync).
- Per-domain `*ServiceConstants` classes partially duplicate Kafka group / misc
  constants.

## 5. Dependency risk register

| Risk | Where | Consequence |
|---|---|---|
| Event contract change rebuilds the world | starter-common events | any producer/consumer tweak forces full-reactor rebuild + redeploy of all 5 deployables |
| Role rule change requires platform release | FkApiRoleRegistry | authorization is a library upgrade, not a service decision |
| Client JARs are heavyweight | `{d}-client` → starter-common | future external consumers inherit Spring/Kafka surface |
| Hub fragility | farm-kart-app-rest | compile-time blast radius of any domain change is the whole app |
| Copy-paste infra | DurableEventGuard ×2 | fixes/features applied to one and not the other |

## 6. Recommended target rules (for Phase 3, not applied yet)

1. `contracts` tier: per-domain `*-events`/`*-api` modules with **zero** dependencies
   beyond validation/Jackson annotations; starter-common keeps only `FkBaseEvent` + SPI.
2. Platform tier (`starter-common`, `common-rest`) must never name a domain (enforced
   by ArchUnit: no `com.farmkart.{domain}` references and no domain-specific literals
   in platform packages — the registry moves out).
3. Business tier: `{d}-rest` may be depended on **only** by its own deployable;
   cross-domain interaction only via `contracts` + HTTP/Kafka.
4. ArchUnit test module runs in `test.yml` and fails the Quality Gate on violation —
   this freezes today's (good) state before any restructuring begins.
