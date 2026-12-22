# ADR-0001 — Record architecture decisions

- **Status**: Accepted
- **Date**: 2026-12-22

## Context

The Phase 1 audit found consequential, undocumented decisions (merging nine domain
modules into farm-kart-app, one shared MySQL schema, Eureka+Gateway, epoch-versioned
Flyway with `outOfOrder`). Without a record, future work re-litigates or accidentally
reverses them.

## Decision

Keep Architecture Decision Records in `docs/architecture/architecture-decisions/`,
numbered `ADR-NNNN-kebab-title.md`, with sections: Status (Proposed → Accepted →
Superseded by ADR-X), Date, Context, Decision, Consequences, and — where relevant —
**Triggers** (the measurable condition under which the decision must be revisited).

A structural change (new deployable, new datastore, new sync service→service edge, new
shared library) requires an ADR before implementation.

## Consequences

Decisions become reviewable in PRs; "why is it like this?" has an answer; the trigger
discipline keeps evolutionary choices (ADR-0002) honest.
