package com.farmkart.dbmigration;

import com.farmkart.starter.common.migration.ContextFlywayRunner;
import com.farmkart.starter.common.migration.FlywayMigrationDefaults;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import javax.sql.DataSource;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Proves the shared MySQL database's single flat Flyway run (central
 * db-migration module) for both paths the platform must support: fresh
 * installation from an empty database, and in-place upgrade of an environment
 * that was migrated during the per-context split era.
 */
@Testcontainers(disabledWithoutDocker = true)
class MySqlContextMigrationTest {

    private static final String LOCATION = "classpath:db/migration/mysql";

    /** Mirrors the legacy context-table list wired in FarmKartAppConfig. */
    private static final List<String> LEGACY_TABLES = List.of(
            "flyway_schema_history_core",
            "flyway_schema_history_farmer",
            "flyway_schema_history_buyer",
            "flyway_schema_history_logistics",
            "flyway_schema_history_warehouse",
            "flyway_schema_history_market_price",
            "flyway_schema_history_admin",
            "flyway_schema_history_product_catalog",
            "flyway_schema_history_reporting",
            "flyway_schema_history_ai_advisory");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0");

    @Test
    void freshInstallMigratesEverythingIntoOneHistory() throws Exception {
        DataSource ds = databaseDataSource("fresh_install");

        new ContextFlywayRunner(ds, LOCATION, LEGACY_TABLES).run();

        long applied = MigrationTestSupport.count(ds,
                "SELECT COUNT(*) FROM flyway_schema_history WHERE success = 1 AND type = 'SQL'");
        assertThat(applied).isEqualTo(migrationFileCount());
        // Configuration, application and login data stays in MySQL ...
        assertThat(MigrationTestSupport.tableExists(ds, "users")).isTrue();
        assertThat(MigrationTestSupport.tableExists(ds, "refresh_tokens")).isTrue();
        assertThat(MigrationTestSupport.tableExists(ds, "audit_logs")).isTrue();
        assertThat(MigrationTestSupport.tableExists(ds, "event_outbox")).isTrue();
        // ... business read/write data ends up in Postgres (FARM-033 drops it here).
        assertThat(MigrationTestSupport.tableExists(ds, "farmers")).isFalse();
        assertThat(MigrationTestSupport.tableExists(ds, "crops")).isFalse();
        assertThat(MigrationTestSupport.tableExists(ds, "warehouses")).isFalse();
        // No split-era tables appear on a fresh install.
        assertThat(MigrationTestSupport.tableExists(ds, "flyway_schema_history_core")).isFalse();

        // Second run must be a no-op: validation passes, nothing re-applies.
        assertThatCode(() -> new ContextFlywayRunner(ds, LOCATION, LEGACY_TABLES).run())
                .doesNotThrowAnyException();
    }

    @Test
    void upgradeFromSplitHistoriesMergesWithoutReapplying() throws Exception {
        DataSource ds = databaseDataSource("legacy_upgrade");

        // Simulate a split-era environment: applied rows live in a per-context
        // history table and the combined table does not exist.
        FlywayMigrationDefaults.loadForContext(ds, "flyway_schema_history_core", LOCATION).migrate();
        long splitRows = MigrationTestSupport.count(ds,
                "SELECT COUNT(*) FROM flyway_schema_history_core WHERE success = 1 AND type = 'SQL'");
        assertThat(MigrationTestSupport.tableExists(ds, "flyway_schema_history")).isFalse();

        // The combined runner must merge the rows and re-apply nothing.
        assertThatCode(() -> new ContextFlywayRunner(ds, LOCATION, LEGACY_TABLES).run())
                .doesNotThrowAnyException();

        long mergedRows = MigrationTestSupport.count(ds,
                "SELECT COUNT(*) FROM flyway_schema_history WHERE success = 1 AND type = 'SQL'");
        assertThat(mergedRows).isEqualTo(splitRows);
        // The split-era table stays in place as an inert record.
        assertThat(MigrationTestSupport.tableExists(ds, "flyway_schema_history_core")).isTrue();
    }

    private static long migrationFileCount() throws Exception {
        Resource[] resources = new PathMatchingResourcePatternResolver()
                .getResources(LOCATION.replaceFirst("^classpath:", "classpath*:") + "/V*.sql");
        return resources.length;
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
