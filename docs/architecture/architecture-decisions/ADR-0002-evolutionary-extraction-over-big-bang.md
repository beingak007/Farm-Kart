# ADR-0002 — Evolve the modular monolith; extract services by evidence, not by default

- **Status**: Proposed
- **Date**: 2026-12-22

## Context

farm-kart-app hosts ten cleanly-bounded domain modules (audit: zero cross-domain
imports, zero cross-domain FKs). The platform also has effectively no tests, no
metrics/tracing, single-host deployments, and no outbox — so a big-bang split would
distribute an unverified system and multiply its failure points. Meanwhile the stated
objectives (independent deployment/scaling, failure isolation) are real.

## Decision

1. farm-kart-app remains the core deployable, hardened first (tests, ArchUnit,
   observability, outbox, schema-per-context, replication) — Stage 1.
2. Services are extracted via the **strangler pattern** behind the existing gateway
   routes, one at a time, in this candidate order, each gated by triggers:
   - **catalog-service** (Catalog & Search) — triggers: search/catalog read load
     measurably distorting app latency; ES incidents impacting commerce; catalog deploy
     cadence blocked by app release train.
   - **fulfillment-service** (warehouse + logistics + live geo) — triggers:
     live-location write volume affecting app GC/DB; field-ops needing independent
     release cadence.
   - **identity-service** — triggers: second client platform, SSO/compliance isolation.
   - **ordering/payments** — last; triggers: PSP/PCI scope, or write volume beyond
     replica+DB tuning.
3. An extraction requires, before cutover: contract tests for its API, its own schema
   with independent Flyway history, outbox-published events, dashboards, and a
   documented rollback (route flip back to the monolith implementation).
4. No other module is extracted without a new ADR naming its trigger evidence.

## Consequences

- Objectives 1/2/14 are achieved incrementally with bounded risk; the gateway contract
  (`/api/v1/...`) shields clients from topology changes.
- Cost: dual implementations exist briefly during each strangler window; the monolith's
  internal discipline must be machine-enforced (ArchUnit) to stay extraction-ready.
- Anti-goal made explicit: a service per Maven module is rejected.
