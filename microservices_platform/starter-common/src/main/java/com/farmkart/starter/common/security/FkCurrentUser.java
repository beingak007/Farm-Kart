package com.farmkart.starter.common.security;

import java.util.Optional;

/**
 * Who is acting on the current thread — set per request by the JWT filter in
 * common-rest and cleared when the request ends. Empty on schedulers, Kafka
 * listeners and ingestion jobs, so rows they write carry no user attribution.
 *
 * <p>Read by {@code FkAuditEntity} to stamp created/updated user columns.</p>
 */
public final class FkCurrentUser {

    /** Snapshot of the acting user; name fields may be null when the token carries only an id. */
    public record Acting(Long userId, String userName, String displayName) {}

    private static final ThreadLocal<Acting> CURRENT = new ThreadLocal<>();

    private FkCurrentUser() {}

    public static void set(Long userId, String userName, String displayName) {
        CURRENT.set(new Acting(userId, userName, displayName));
    }

    public static Optional<Acting> get() {
        return Optional.ofNullable(CURRENT.get());
    }

    /** Must run in a finally block of whoever called {@link #set}: ThreadLocals outlive pooled requests. */
    public static void clear() {
        CURRENT.remove();
    }
}
