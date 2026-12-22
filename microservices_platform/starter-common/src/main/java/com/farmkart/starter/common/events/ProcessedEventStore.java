package com.farmkart.starter.common.events;

/**
 * Durable record of processed event ids, backing {@link DurableEventGuard}.
 * Each consuming service provides an implementation over its own storage
 * (e.g. a {@code processed_domain_events} table), so idempotency survives
 * restarts and scales across instances.
 */
public interface ProcessedEventStore {

    /** Returns true when the given event id has already been processed. */
    boolean alreadyProcessed(String eventId);

    /**
     * Records the event id as processed. Implementations must enforce
     * uniqueness on the event id (e.g. primary key) so concurrent duplicates
     * surface as {@link org.springframework.dao.DataIntegrityViolationException}.
     */
    void markProcessed(String eventId, String topic);
}
