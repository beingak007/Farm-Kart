package com.farmkart.dbmigration;

import com.farmkart.starter.common.migration.ContextFlywayRunner;
import com.farmkart.starter.common.migration.FlywayContextDescriptor;
import com.farmkart.starter.common.migration.FlywayMigrationDefaults;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import javax.sql.DataSource;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Proves the shared MySQL database's per-context Flyway split (ADR-0005 Stage 1a)
 * for both paths the platform must support:
 * fresh installation from an empty database, and in-place upgrade of an
 * environment that was migrated with the pre-split combined history.
 */
@Testcontainers(disabledWithoutDocker = true)
class MySqlContextMigrationTest {

    /** Mirrors the context list wired in FarmKartAppConfig. */
    private static final List<FlywayContextDescriptor> CONTEXTS = List.of(
            new FlywayContextDescriptor("core", "classpath:db/migration/mysql/farmkart_main/core"),
            new FlywayContextDescriptor("farmer", "classpath:db/migration/mysql/farmkart_main/farmer"),
            new FlywayContextDescriptor("buyer", "classpath:db/migration/mysql/farmkart_main/buyer"),
            new FlywayContextDescriptor("logistics", "classpath:db/migration/mysql/farmkart_main/logistics"),
            new FlywayContextDescriptor("warehouse", "classpath:db/migration/mysql/farmkart_warehouse/warehouse"),
            new FlywayContextDescriptor("market_price", "classpath:db/migration/mysql/farmkart_main/market_price"),
            new FlywayContextDescriptor("admin", "classpath:db/migration/mysql/farmkart_main/admin"),
            new FlywayContextDescriptor("product_catalog", "classpath:db/migration/mysql/farmkart_main/product_catalog"),
            new FlywayContextDescriptor("reporting", "classpath:db/migration/mysql/farmkart_main/reporting"),
            new FlywayContextDescriptor("ai_advisory", "classpath:db/migration/mysql/farmkart_main/ai_advisory"));

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0");

    @Test
    void freshInstallMigratesEveryContextWithItsOwnHistory() throws Exception {
        DataSource ds = databaseDataSource("fresh_install");

        new ContextFlywayRunner(ds, CONTEXTS).run();

        for (FlywayContextDescriptor context : CONTEXTS) {
            assertThat(MigrationTestSupport.tableExists(ds, context.historyTable()))
                    .as("history table for context %s", context.name())
                    .isTrue();
            long applied = MigrationTestSupport.count(ds,
                    "SELECT COUNT(*) FROM " + context.historyTable() + " WHERE success = 1 AND type = 'SQL'");
            assertThat(applied)
                    .as("applied migrations for context %s", context.name())
                    .isEqualTo(versionCount(context));
        }
        assertThat(MigrationTestSupport.tableExists(ds, "users")).isTrue();
        assertThat(MigrationTestSupport.tableExists(ds, "farmers")).isTrue();
        assertThat(MigrationTestSupport.tableExists(ds, "crops")).isTrue();
        assertThat(MigrationTestSupport.tableExists(ds, "flyway_schema_history")).isFalse();

        // Second run must be a no-op: validation passes, nothing re-applies.
        assertThatCode(() -> new ContextFlywayRunner(ds, CONTEXTS).run()).doesNotThrowAnyException();
    }

    @Test
    void upgradeFromCombinedHistorySeedsPerContextHistoriesWithoutReapplying() throws Exception {
        DataSource ds = databaseDataSource("legacy_upgrade");

        // Simulate a pre-split environment: one combined Flyway run over all locations.
        String[] allLocations = CONTEXTS.stream()
                .map(FlywayContextDescriptor::location)
                .toArray(String[]::new);
        FlywayMigrationDefaults.load(ds, allLocations).migrate();
        long combinedRows = MigrationTestSupport.count(ds,
                "SELECT COUNT(*) FROM flyway_schema_history WHERE success = 1 AND type = 'SQL'");

        // The split runner must seed per-context histories and re-apply nothing.
        assertThatCode(() -> new ContextFlywayRunner(ds, CONTEXTS).run()).doesNotThrowAnyException();

        long seededTotal = 0;
        for (FlywayContextDescriptor context : CONTEXTS) {
            long applied = MigrationTestSupport.count(ds,
                    "SELECT COUNT(*) FROM " + context.historyTable() + " WHERE success = 1 AND type = 'SQL'");
            assertThat(applied)
                    .as("seeded history rows for context %s", context.name())
                    .isEqualTo(versionCount(context));
            seededTotal += applied;
        }
        assertThat(seededTotal).isEqualTo(combinedRows);
        // Legacy combined history stays in place as an inert record.
        assertThat(MigrationTestSupport.tableExists(ds, "flyway_schema_history")).isTrue();
    }

    private static long versionCount(FlywayContextDescriptor context) {
        return ContextFlywayRunner.migrationVersionsIn(context.location()).size();
    }

    /** Creates a dedicated database inside the container and returns a DataSource for it. */
    private static DataSource databaseDataSource(String databaseName) throws Exception {
        String rootUrl = baseUrl() + "/?allowPublicKeyRetrieval=true&useSSL=false";
        DataSource rootDs = MigrationTestSupport.dataSource(
                new com.mysql.cj.jdbc.Driver(), rootUrl, "root", MYSQL.getPassword());
        MigrationTestSupport.execute(rootDs, "CREATE DATABASE IF NOT EXISTS " + databaseName);
        String url = baseUrl() + "/" + databaseName + "?allowPublicKeyRetrieval=true&useSSL=false";
        return MigrationTestSupport.dataSource(new com.mysql.cj.jdbc.Driver(), url, "root", MYSQL.getPassword());
    }

    private static String baseUrl() {
        return "jdbc:mysql://" + MYSQL.getHost() + ":" + MYSQL.getFirstMappedPort();
    }
}
