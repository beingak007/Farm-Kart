package com.farmkart.contracts.events;

import java.time.Instant;
import java.util.UUID;

/**
 * Base event envelope for all Farm Kart Kafka messages.
 * Every domain event extends or embeds this structure.
 *
 * <p>Lives in the dependency-free contracts module: callers pass the service
 * origin as a plain string (see each module's {@code *ServiceConstants.SERVICE_ORIGIN}).
 */
public record FkBaseEvent(
        String eventId,       // UUID v4 — idempotency key
        String eventType,     // e.g. "farmkart.order.created"
        String serviceOrigin, // e.g. "order-service"
        Instant occurredAt
) {
    public FkBaseEvent(String eventType, String serviceOrigin) {
        this(UUID.randomUUID().toString(), eventType, serviceOrigin, Instant.now());
    }
}
