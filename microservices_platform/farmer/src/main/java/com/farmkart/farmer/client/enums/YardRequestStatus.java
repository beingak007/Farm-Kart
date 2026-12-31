package com.farmkart.farmer.client.enums;

/**
 * Lifecycle of a farmer → yard delivery request. The business rule the states
 * enforce: the farmer takes material to the yard only after the yard has
 * accepted — so {@link #COMPLETED} is reachable only from {@link #ACCEPTED}.
 */
public enum YardRequestStatus {
    /** Farmer has asked; yard has not decided. */
    PENDING,
    /** Yard agreed to the offer; farmer may bring the material. */
    ACCEPTED,
    /** Yard declined; nothing moves. */
    REJECTED,
    /** Farmer withdrew while still pending. */
    CANCELLED,
    /** Material delivered to the yard. */
    COMPLETED
}
