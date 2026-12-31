package com.farmkart.dbmigration;

import com.farmkart.starter.common.migration.FlywayMigrationDefaults;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Fresh-install coverage for the PostgreSQL databases: the business DB
 * (farmkart_app, flat central location), the framework engine DB and the
 * warehouse-app DB, each with its own (default) Flyway history. Also
 * exercises validate-on-migrate on a second run (ADR-0005).
 */
@Testcontainers(disabledWithoutDocker = true)
class PostgresMigrationTest {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Test
    void businessDatabaseMigratesFromZeroWithSeeds() throws Exception {
        DataSource ds = databaseDataSource("farmkart_app");

        FlywayMigrationDefaults.load(ds, "classpath:db/migration/postgresql").migrate();

        assertThat(MigrationTestSupport.tableExists(ds, "farmers")).isTrue();
        assertThat(MigrationTestSupport.tableExists(ds, "products")).isTrue();
        assertThat(MigrationTestSupport.tableExists(ds, "mandi_prices")).isTrue();
        assertThat(MigrationTestSupport.tableExists(ds, "warehouses")).isTrue();
        assertThat(MigrationTestSupport.count(ds, "SELECT COUNT(*) FROM crops")).isEqualTo(12);
        assertThat(MigrationTestSupport.count(ds, "SELECT COUNT(*) FROM crop_categories")).isEqualTo(7);
        assertThatCode(() ->
                FlywayMigrationDefaults.load(ds, "classpath:db/migration/postgresql").migrate())
                .doesNotThrowAnyException();
    }

    @Test
    void frameworkDatabaseMigratesFromZeroAndRevalidates() throws Exception {
        DataSource ds = databaseDataSource("farmkart_framework");

        FlywayMigrationDefaults.load(ds, "classpath:db/migration/farmkart_framework").migrate();

        assertThat(MigrationTestSupport.tableExists(ds, "fk_models")).isTrue();
        assertThat(MigrationTestSupport.tableExists(ds, "fk_views")).isTrue();
        assertThatCode(() ->
                FlywayMigrationDefaults.load(ds, "classpath:db/migration/farmkart_framework").migrate())
                .doesNotThrowAnyException();
    }

    @Test
    void warehouseAppDatabaseMigratesFromZero() throws Exception {
        DataSource ds = databaseDataSource("farmkart_warehouse_app");

        FlywayMigrationDefaults.load(ds, "classpath:db/migration/farmkart_warehouse_app").migrate();

        assertThat(MigrationTestSupport.tableExists(ds, "warehouse_photos")).isTrue();
        assertThat(MigrationTestSupport.tableExists(ds, "warehouse_booking_live")).isTrue();
    }

    /** Creates a dedicated database inside the container and returns a DataSource for it. */
    private static DataSource databaseDataSource(String databaseName) throws Exception {
        DataSource adminDs = MigrationTestSupport.dataSource(
                new org.postgresql.Driver(), POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        MigrationTestSupport.execute(adminDs, "CREATE DATABASE " + databaseName);
        String url = "jdbc:postgresql://" + POSTGRES.getHost() + ":" + POSTGRES.getFirstMappedPort()
                + "/" + databaseName;
        return MigrationTestSupport.dataSource(
                new org.postgresql.Driver(), url, POSTGRES.getUsername(), POSTGRES.getPassword());
    }
}
