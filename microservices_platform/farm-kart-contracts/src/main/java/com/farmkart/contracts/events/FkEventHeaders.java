package com.farmkart.contracts.events;

/**
 * Kafka record header names shared by every FarmKart producer and consumer.
 *
 * <p>Transport-level event metadata (schema version, request correlation)
 * travels as record headers rather than payload fields so the JSON payload
 * contracts stay frozen for existing consumers.</p>
 */
public final class FkEventHeaders {

    /** Correlation id propagated from the originating request (MDC {@code requestId}). */
    public static final String CORRELATION_ID = "fk-correlation-id";

    /** Schema version of the payload. Bumped only on breaking payload changes. */
    public static final String EVENT_VERSION = "fk-event-version";

    /** The payload schema version currently written by all producers. */
    public static final String CURRENT_EVENT_VERSION = "1";

    private FkEventHeaders() {
    }
}
