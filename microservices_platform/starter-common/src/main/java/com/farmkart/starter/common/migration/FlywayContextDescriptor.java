package com.farmkart.starter.common.migration;

/**
 * One migration context sharing a database with others: a name (matching its
 * migration directory, e.g. {@code core} or {@code market_price}) and its
 * classpath location. Each context gets its own Flyway history table so its
 * schema evolution is independent (ADR-0005 Stage 1a).
 */
public record FlywayContextDescriptor(String name, String location) {

    private static final String HISTORY_TABLE_PREFIX = "flyway_schema_history_";

    /** The context's Flyway history table, e.g. {@code flyway_schema_history_core}. */
    public String historyTable() {
        return HISTORY_TABLE_PREFIX + name;
    }
}
