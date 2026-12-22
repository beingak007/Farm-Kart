package com.farmkart.starter.common.events;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

/**
 * Idempotent event processing guard backed by a {@link ProcessedEventStore}.
 *
 * <p>Runs the consumer action and records the event id in one transaction, so a
 * redelivered Kafka message (at-least-once delivery) is skipped instead of
 * reprocessed. Replaces the per-service copies that previously lived in the
 * notification and admin modules.
 */
public class DurableEventGuard {

    private static final Logger log = LoggerFactory.getLogger(DurableEventGuard.class);

    private final ProcessedEventStore store;

    public DurableEventGuard(ProcessedEventStore store) {
        this.store = store;
    }

    /**
     * Runs {@code action} only once per {@code eventId}; events without an id
     * are always processed.
     *
     * @return true if the action ran, false when the event was a duplicate
     */
    @Transactional
    public boolean runOnce(String eventId, String topic, Runnable action) {
        if (eventId == null || eventId.isBlank()) {
            action.run();
            return true;
        }
        if (store.alreadyProcessed(eventId)) {
            log.debug("Skipping duplicate event eventId={} topic={}", eventId, topic);
            return false;
        }
        action.run();
        try {
            store.markProcessed(eventId, topic);
            return true;
        } catch (DataIntegrityViolationException ex) {
            log.debug("Concurrent duplicate event eventId={} topic={}", eventId, topic);
            return false;
        }
    }
}
