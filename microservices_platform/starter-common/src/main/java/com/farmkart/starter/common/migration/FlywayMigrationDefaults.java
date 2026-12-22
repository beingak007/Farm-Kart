package com.farmkart.starter.common.migration;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;

import javax.sql.DataSource;

/**
 * Shared Flyway settings aligned with Farm Kart microservices_boot conventions:
 * epoch-based versions, baseline-on-migrate, out-of-order merges.
 *
 * <p>Since Phase 5 (ADR-0005), {@code validateOnMigrate} is ON everywhere: an
 * edited applied migration must fail fast instead of drifting silently. If a
 * legitimate drift exists (e.g. a historical hand-edit), fix the file to match
 * the applied checksum or run {@code flyway repair} deliberately — never ship
 * with validation off.
 */
public final class FlywayMigrationDefaults {

    private FlywayMigrationDefaults() {
    }

    /** Loads Flyway with the shared defaults and the default history table. */
    public static Flyway load(DataSource dataSource, String... locations) {
        return configure(dataSource, locations).load();
    }

    /**
     * Loads Flyway with the shared defaults and a context-specific history table,
     * for databases shared by several migration contexts (ADR-0005 Stage 1a).
     */
    public static Flyway loadForContext(DataSource dataSource, String historyTable, String... locations) {
        return configure(dataSource, locations).table(historyTable).load();
    }

    private static FluentConfiguration configure(DataSource dataSource, String... locations) {
        return Flyway.configure()
                .dataSource(dataSource)
                .locations(locations)
                .baselineOnMigrate(true)
                .outOfOrder(true)
                .validateOnMigrate(true);
    }
}
