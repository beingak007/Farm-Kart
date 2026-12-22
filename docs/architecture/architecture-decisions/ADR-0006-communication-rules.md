# ADR-0006 — Communication rules: sync via gateway, async via events, sagas over distributed transactions

- **Status**: Accepted — async backbone (point 2) and the first saga step implemented
  in Phase 6; sync-edge resilience (point 1) and the locator rule (point 5)
  implemented in Phase 7 (ADR-0008)
- **Date**: 2026-12-22

## Context

Today the only service→service sync edge is agent → farm-kart-app (no timeouts or
breakers); cross-domain effects flow via Kafka (good) or in-process calls inside the
monolith. Extraction will tempt new sync edges; unmanaged, they recreate the monolith
as a distributed call graph.

## Decision

1. **Sync (REST)** is for request/response the caller needs *now*: clients → gateway →
   service; agent → services (read-mostly tools). Every sync edge declares connect/read
   timeouts, a circuit breaker (Resilience4j), retries only on idempotent GETs, and a
   fallback. New service→service sync edges require an ADR.
2. **Async (Kafka domain events)** is the default for cross-context effects
   (notification, audit, projections, payment/order/fulfillment progression), with the
   outbox + idempotent consumers + DLT from ADR-0004.
3. **No distributed transactions, ever.** Multi-context workflows are **sagas** with
   explicit states and compensations. First saga: order↔payment — order enters
   `PENDING_PAYMENT`; `PAYMENT_SUCCESS` confirms, `PAYMENT_FAILED`/timeout cancels and
   releases stock. Second: `ORDER_CONFIRMED` → fulfillment creates shipment.
4. **Correlation**: `X-Request-Id`/W3C trace context propagate through gateway, all
   sync calls, outbox records and Kafka headers; `correlationId` joins `FkBaseEvent`.
5. The gateway's discovery-locator auto-routing stays **disabled**; only declared routes
   exist.

## Implementation (Phase 6, 2026-12-22)

Point 2 is live: transactional outbox + retry/DLT + idempotent consumers (details in
ADR-0004 and `EVENT_COMMUNICATION.md`). Point 3, first saga step:
`OrderPaymentStatusConsumer` (group `farmkart-order-saga`) consumes
`PAYMENT_SUCCESS`/`PAYMENT_FAILED` and advances `Order.paymentStatus`
(PENDING→PAID/FAILED, monotonic — settled payments never downgrade), confirming a
still-`PLACED` order on success. The existing order model has no `PENDING_PAYMENT`
state or stock reservation yet, so payment-timeout cancellation and stock release are
deferred to the ordering workstream that introduces them (with a PSP integration);
`ORDER_CONFIRMED` publication waits for its first consumer (topic stays reserved).
Point 4 is implemented as the `fk-correlation-id` Kafka header from the MDC request id
(not an `FkBaseEvent` field — see ADR-0004 amendment); full W3C trace context arrives
with Phase 8 observability.

## Consequences

- Failure isolation matches the matrix in `SERVICE_DEPENDENCY_MATRIX.md` §5; a slow
  downstream trips a breaker instead of exhausting app threads.
- Sagas make intermediate states first-class (UI must render `PENDING_PAYMENT`
  honestly) — more states, fewer lies.
- Event-carried state transfer may duplicate small amounts of data into consumers'
  read models; that is accepted and preferred over cross-context queries.
