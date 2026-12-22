# ADR-0003 — Bounded context map: what is (and is not) a service

- **Status**: Proposed
- **Date**: 2026-12-22

## Context

The transformation brief lists 16 capability areas (identity, users, farmer, buyer,
catalog, orders, payments, inventory, warehouse, logistics, pricing, market price,
notification, search, reporting, AI advisory) and instructs: do not split because
smaller looks modern. The audit provides the facts: table ownership, event flows,
traffic shape, existing separations (notification, agent already standalone).

## Decision

Contexts and verdicts (cards in `SERVICE_BOUNDARIES.md`):

| Context | Covers | Service? |
|---|---|---|
| Identity & Access | identity **+ user management** (one transactional unit: users, roles, refresh tokens, OTP, OAuth) | In-app; extraction trigger in ADR-0002 |
| Farmer / Buyer | onboarding & profiles | In-app, no trigger foreseen |
| Catalog & Search | **both** catalog models (core products/categories + crops) **+ search** (private ES projection) | Extraction candidate #1; unify the two models first |
| Ordering | order lifecycle; **inventory as a capability** (stock reservation), not a service | In-app; extracted last if ever |
| Payments | payments, payouts, settlements | In-app; own schema now; PSP/PCI triggers extraction |
| Fulfillment | **warehouse + logistics** + live geo tracking (one operational capability; splitting creates a chatty pair) | Extraction candidate #2 |
| Market Price | mandi reference data | In-app; scaling via cache/replicas, not extraction |
| Reporting | event-fed read models | In-app; async-only consumer |
| AI Advisory | recommendations, forecasts | In-app |
| Notification | template delivery (absorbs SmsGateway) | **Separate (exists)** |
| Agent | LLM agent + tool calls | **Separate (exists)** |
| Admin & Audit | admin APIs + event-fed audit | In-app |
| Framework | metadata/grid engine | Library + its PG DB; never a service |

Rejected as standalone services: **user management** (inseparable from identity),
**inventory** (a `stock` column + future reservations; no allocation domain),
**pricing** (no engine exists; attribute on listings), **search** (projection of
catalog), and one-service-per-module.

## Consequences

- Every requested capability has an owner; API namespaces, schemas and events are
  assigned per context regardless of deployment stage.
- The two-catalog unification becomes explicit scheduled work (pre-extraction).
- Revisiting any verdict = new ADR with evidence (e.g. a real dynamic-pricing or
  multi-warehouse-allocation requirement).
