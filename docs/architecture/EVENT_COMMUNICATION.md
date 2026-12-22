# FARMKART — Event Communication Reference

> Phase 6 — 2026-12-22. The operational truth for Kafka messaging: who owns which
> topic, what delivery guarantees hold, how the outbox/retry/DLT machinery works, and
> the rules for adding events. Design rationale: ADR-0004 (contracts/outbox),
> ADR-0006 (communication rules). Producer/consumer topology detail:
> `SERVICE_DEPENDENCY_MATRIX.md`.

## 1. Delivery guarantees (what a consumer may assume)

| Property | Guarantee | Mechanism |
|---|---|---|
| Publish atomicity | An event exists **iff** its business transaction committed | Transactional outbox: `DomainEventPublisher` writes `event_outbox` in the caller's transaction; `OutboxRelay` delivers after commit |
| Delivery | **At-least-once** — duplicates are normal, loss is a bug | Relay marks a row published only after a confirmed Kafka send; crash in between replays the row |
| Ordering | Per partition key (aggregate id), per topic | Keyed sends; the relay stops a batch on transient failure instead of skipping ahead |
| Consumer failure | 3 retries with exponential backoff (1s/2s/4s), then the record parks on `<topic>.DLT` | Platform `DefaultErrorHandler` + `DeadLetterPublishingRecoverer` (starter-common) |
| Poison messages | Never block a partition | `ErrorHandlingDeserializer` → straight to `<topic>.DLT` |
| Duplicate handling | Consumer's duty | `DurableEventGuard` + `processed_domain_events`, or naturally idempotent writes (see §5) |

**Consequences for authors**: every listener must tolerate replays; nothing may assume
exactly-once; cross-topic ordering does not exist — model workflows as sagas, not as
assumed sequences.

## 2. Transactional outbox

Enabled per deployable with `farmkart.outbox.enabled=true` + an `event_outbox` table in
its own migrations. Today **farm-kart-app is the only publisher**, so it is the only
deployable with the table (core context, `V1797943284__FARM-026_event_outbox.sql`);
notification and agent publish nothing.

- `OutboxEventWriter` (starter-common `outbox` package) serializes the payload (JSON +
  FQCN) and inserts within the ongoing transaction via `DataSourceUtils` — an insert
  failure rolls the business transaction back (atomicity is the point).
- `OutboxRelay` polls every 500 ms (`farmkart.outbox.poll-interval-ms`), claims up to
  100 rows `FOR UPDATE SKIP LOCKED` (multi-instance safe), rehydrates the payload
  (only `com.farmkart.*` types are ever loaded), sends through the normal
  `KafkaTemplate`/`JsonSerializer` (so type headers stay consistent), and marks rows
  published. Transient Kafka failures stop the batch (retried next poll, order kept);
  rows that cannot be rehydrated are retried up to 10 attempts, then stay parked with
  `last_error` for operators. Published rows purge after 7 days.
- Services **without** the property keep the legacy direct mode: send after commit
  (no ghost events; a crash between commit and send can still lose one — acceptable
  only for non-publishers).
- Covered by `OutboxFlowTest` (Testcontainers MySQL + mocked KafkaTemplate).

## 3. Event versioning and correlation (Kafka headers)

Owned by `FkEventHeaders` (contracts):

| Header | Value | Rule |
|---|---|---|
| `fk-event-version` | `"1"` | Additive payload changes don't bump it. A breaking change bumps the version; the producer dual-publishes and consumers accept both until migration completes. Messages without the header are version 1. |
| `fk-correlation-id` | MDC `requestId` of the originating request | Set by the publisher (outbox column → header). Absent for events not born from a request. Consumers include it in logs; full W3C tracing arrives in Phase 8. |

Payload envelope (`FkBaseEvent`: eventId, eventType, serviceOrigin, occurredAt) is
frozen — transport metadata goes in headers, never new envelope fields (ADR-0004
amendment).

## 4. Topic ownership

Exactly one context owns (publishes) each topic; everything else only consumes. The
live/reserved split is mirrored in `FkTopics` — publish to a reserved topic only after
adding its contract record, moving the constant to the live section, and extending this
table.

| Topic | Owner (producer) | Consumers today | Notes |
|---|---|---|---|
| `farmkart.user.registered` | core app — auth | admin audit, notification | |
| `farmkart.farmer.created` / `farmer.verified` | core app — farmer | admin audit, notification | |
| `farmkart.buyer.created` | core app — buyer | admin audit | |
| `farmkart.crop.listed` | core app — product_catalog | admin audit | ES projection consumes via service layer |
| `farmkart.order.created` / `order.cancelled` | core app — ordering | admin audit, notification (created) | |
| `farmkart.payment.success` / `payment.failed` | core app — payments | admin audit, notification (success), **order saga** | saga group `farmkart-order-saga` |
| `farmkart.shipment.created` / `shipment.delivered` | core app — logistics | admin audit, notification (delivered) | |
| `farmkart.warehouse.booked` / `warehouse.live.location` | core app — warehouse | admin audit | |
| `farmkart.market.price.updated` | core app — market_price | admin audit | |
| `farmkart.sheet.uploaded` | core app — sheet ingestion | core app (processing) | |
| `farmkart.notification.triggered` | any service (request) | notification | notification owns the contract |
| *reserved* (16 topics) | future owners listed in `FkTopics` | none | no producer/consumer in code |

Every topic gets a `.DLT` companion (14-day retention) from `init-topics.sh`; DLT
partition counts must equal the source topic's (the recoverer keeps the partition).

## 5. Saga: order ↔ payment (ADR-0006, step 1 implemented)

```
OrderService.createOrder ──ORDER_CREATED──▶ (audit, notification)
PaymentService.handleWebhook (PSP webhook)
   ├─ PAYMENT_SUCCESS ──▶ OrderPaymentStatusConsumer: paymentStatus → PAID,
   │                       order PLACED → CONFIRMED
   └─ PAYMENT_FAILED  ──▶ paymentStatus → FAILED (order stays PLACED; user may retry)
```

- **Idempotency by monotonic state**, not the shared guard: the deployable's
  `processed_domain_events` store is keyed by event id alone and already records these
  events for the in-process audit consumer — a second guard user in the same JVM would
  be starved. Re-applying PAID is harmless; PAID/REFUNDED never downgrade to FAILED.
  (Follow-up when a third in-process consumer appears: add a consumer column to the
  guard's key.)
- **Deferred deliberately**: `PENDING_PAYMENT` initial state, payment-timeout
  cancellation and stock release need a PSP integration + stock reservation model that
  don't exist yet; `ORDER_CONFIRMED` publication waits for its first consumer.

## 6. Rules for new events

1. Contract record + topic constant in `farm-kart-contracts` (live section, owner
   noted); topic + `.DLT` added to `init-topics.sh`.
2. Publish only through `DomainEventPublisher` — direct `KafkaTemplate` use outside
   starter-common fails `ArchitectureRulesTest.kafkaPublishingGoesThroughThePlatformPublisher`.
3. Key by aggregate id; payload carries ids + the facts consumers need (event-carried
   state), never entities.
4. Consumers: own consumer group per logical reaction; idempotent via guard or
   monotonic writes; update §4 and `SERVICE_DEPENDENCY_MATRIX.md`.
5. DLT is an operator queue, not a bin: Prometheus alerts fire on DLT inflow and on
   outbox backlog/parked rows (`infra/observability/prometheus/alerts.yml`, Phase 8).
   Replay = consume from DLT and re-publish to the source topic once the defect is
   fixed. Correlate a parked record with its origin via `fk-correlation-id`.
