# ADR-0004 — Event contracts out of starter-common; transactional outbox for publishers

- **Status**: Accepted — implemented in Phase 6 (contracts tier already in Phase 3);
  point 2 amended: version + correlation travel as **Kafka headers**, not envelope fields
- **Date**: 2026-12-22

## Context

Audit findings G-05/G-12: all 14 domain event records + `FkTopics` live in
starter-common (any event change rebuilds every deployable); events are published from
inside `@Transactional` methods (dual-write: committed orders with lost events, or
rolled-back orders with ghost events); `DurableEventGuard` is copy-pasted in
notification and admin; no DLQ, no event versioning; 19 topic constants have no
publisher.

## Decision

1. **Contracts tier**: per-context `{context}-events` modules (interim: one
   `farm-kart-contracts` module, **implemented in Phase 3**) containing event records,
   topic names **and the `FkBaseEvent` envelope**, depending on nothing internal (plain
   JDK types; publishers pass the service origin as the existing `SERVICE_ORIGIN`
   string constants, so the envelope needs no enum from starter-common).
   starter-common keeps the `DomainEventPublisher` SPI and the shared
   `DurableEventGuard`/`ProcessedEventStore` idempotency mechanism. Platform modules may
   not name domains (ArchUnit-enforced).
2. **Versioning & correlation** *(amended at implementation)*: schema version and
   correlation id travel as **Kafka record headers** (`fk-event-version`, starting at
   `"1"`, and `fk-correlation-id` propagated from the MDC request id), with the names
   owned by `FkEventHeaders` in the contracts module — not as `FkBaseEvent` fields.
   Rationale: headers change no JSON wire format (zero consumer churn, no
   old-message/new-record mismatch) and keep transport metadata out of the payload
   contract. Compatibility rule unchanged: additive payload changes only within a
   version; breaking change ⇒ bump the header value, producers dual-publish and
   consumers read both during migration.
3. **Outbox**: each publishing deployable gets an `event_outbox` table written in the
   same local transaction as the state change; a relay (Spring scheduled poller first;
   Debezium only if lag demands it) publishes to Kafka with at-least-once semantics.
   Direct `KafkaTemplate` sends from transactional code are then banned (ArchUnit).
4. **Consumers**: shared durable idempotency guard (one implementation in the platform
   tier, storage per service) replaces the two copies; every listener gets
   `DefaultErrorHandler` with exponential backoff → `<topic>.DLT`; DLT alerting via the
   observability stack.
5. **Topic hygiene**: `FkTopics` entries without a producer are deleted or explicitly
   marked reserved with an owner; topics are created with explicit partition/retention
   config in `init-topics.sh`.

## Implementation (Phase 6, 2026-12-22)

Outbox: `event_outbox` in the core context (farm-kart-app is the only publishing
deployable; notification/agent publish nothing — notification's unused `KafkaTemplate`
injection was removed). `OutboxEventWriter` (joins the caller's transaction) +
`OutboxRelay` (scheduled `FOR UPDATE SKIP LOCKED` poller, at-least-once, trusted-type
rehydration, poison rows parked after 10 attempts, published rows purged after 7 days)
+ `FkOutboxAutoConfiguration`, gated on `farmkart.outbox.enabled=true`.
`DomainEventPublisher` keeps its API; direct mode (after-commit) remains for services
without the table. Consumers: single `DurableEventGuard`, plus platform-wide
`DefaultErrorHandler` (1s/2s/4s backoff → `<topic>.DLT`) and
`ErrorHandlingDeserializer` for poison pills; `.DLT` companions created in
`init-topics.sh` (14-day retention). Direct `KafkaTemplate` use outside starter-common
is ArchUnit-banned. `FkTopics` split into live/reserved-with-owner sections.
Reference: `docs/architecture/EVENT_COMMUNICATION.md`.

## Consequences

- Payment/order events become reliable (the worst current dual-write closes).
- Event changes rebuild only affected contexts (after Phase 3 module work).
- Costs: outbox adds a table + relay lag (ms–s) per publisher; at-least-once delivery
  makes consumer idempotency mandatory (already the platform's pattern).
