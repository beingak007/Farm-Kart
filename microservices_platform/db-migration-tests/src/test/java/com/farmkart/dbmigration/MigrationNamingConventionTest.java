package com.farmkart.dbmigration;

import com.farmkart.starter.common.migration.FlywayMigrationDefaults;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import javax.sql.DataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Proves the epoch-based migration naming convention behaves identically on
 * MySQL 8 and PostgreSQL 16: both the named ({@code V<epoch>__<name>.sql}) and
 * nameless ({@code V<epoch>.sql}) forms apply, in epoch order; duplicate
 * versions are rejected; editing an applied migration fails checksum
 * validation; and concurrent migrate calls are serialized by Flyway's lock so
 * each migration applies exactly once.
 *
 * <p>Uses {@code filesystem:} locations in temp directories so the tests can
 * author SQL files on the fly for each engine.</p>
 */
@Testcontainers(disabledWithoutDocker = true)
class MigrationNamingConventionTest {

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0");

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Test
    void namedAndNamelessMigrationsApplyInEpochOrderOnMySql(@TempDir Path dir) throws Exception {
        // Deliberately created out of lexical order to prove version ordering.
        Files.writeString(dir.resolve("V1700000002__add_flag.sql"),
                "ALTER TABLE naming_demo ADD COLUMN flag TINYINT(1) NOT NULL DEFAULT 0;");
        Files.writeString(dir.resolve("V1700000001.sql"),
                "CREATE TABLE naming_demo (id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY);");

        DataSource ds = mysqlDatabase("naming_mysql");
        FlywayMigrationDefaults.load(ds, "filesystem:" + dir).migrate();

        assertThat(MigrationTestSupport.tableExists(ds, "naming_demo")).isTrue();
        assertThat(appliedVersions(ds, "SELECT version FROM flyway_schema_history"
                + " WHERE success = 1 AND type = 'SQL' ORDER BY installed_rank"))
                .containsExactly("1700000001", "1700000002");
    }

    @Test
    void namedAndNamelessMigrationsApplyInEpochOrderOnPostgres(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("V1700000002__add_flag.sql"),
                "ALTER TABLE naming_demo ADD COLUMN flag BOOLEAN NOT NULL DEFAULT FALSE;");
        Files.writeString(dir.resolve("V1700000001.sql"),
                "CREATE TABLE naming_demo (id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY);");

        DataSource ds = postgresDatabase("naming_pg");
        FlywayMigrationDefaults.load(ds, "filesystem:" + dir).migrate();

        assertThat(MigrationTestSupport.tableExists(ds, "naming_demo")).isTrue();
        assertThat(appliedVersions(ds, "SELECT version FROM flyway_schema_history"
                + " WHERE success AND type = 'SQL' ORDER BY installed_rank"))
                .containsExactly("1700000001", "1700000002");
    }

    @Test
    void duplicateVersionsAreRejected(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("V1700000001.sql"), "CREATE TABLE dup_a (id INT);");
        Files.writeString(dir.resolve("V1700000001__same_version.sql"), "CREATE TABLE dup_b (id INT);");

        DataSource ds = mysqlDatabase("naming_duplicate");

        assertThatThrownBy(() -> FlywayMigrationDefaults.load(ds, "filesystem:" + dir).migrate())
                .isInstanceOf(FlywayException.class)
                .hasMessageContaining("more than one migration with version 1700000001");
    }

    @Test
    void editingAnAppliedMigrationFailsChecksumValidation(@TempDir Path dir) throws Exception {
        Path migration = dir.resolve("V1700000001__immutable.sql");
        Files.writeString(migration, "CREATE TABLE checksum_demo (id INT);");

        DataSource ds = mysqlDatabase("naming_checksum");
        FlywayMigrationDefaults.load(ds, "filesystem:" + dir).migrate();

        Files.writeString(migration, "CREATE TABLE checksum_demo (id BIGINT);");

        assertThatThrownBy(() -> FlywayMigrationDefaults.load(ds, "filesystem:" + dir).migrate())
                .isInstanceOf(FlywayException.class)
                .hasMessageContaining("checksum mismatch");
    }

    @Test
    void concurrentMigrateCallsApplyEachMigrationExactlyOnce(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("V1700000001__seed.sql"),
                "CREATE TABLE concurrent_demo (id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY);"
                        + "INSERT INTO concurrent_demo () VALUES ();");

        DataSource ds = mysqlDatabase("naming_concurrent");
        int workers = 4;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(workers);
        try {
            List<Future<?>> runs = java.util.stream.IntStream.range(0, workers)
                    .<Future<?>>mapToObj(i -> pool.submit(() -> {
                        start.await();
                        FlywayMigrationDefaults.load(ds, "filesystem:" + dir).migrate();
                        return null;
                    }))
                    .toList();
            start.countDown();
            for (Future<?> run : runs) {
                run.get();
            }
        } finally {
            pool.shutdownNow();
        }

        // Flyway's history-table lock serializes the racers: one applies, the
        // rest see an up-to-date schema. The seed INSERT must exist exactly once.
        assertThat(MigrationTestSupport.count(ds, "SELECT COUNT(*) FROM concurrent_demo")).isEqualTo(1);
        assertThat(MigrationTestSupport.count(ds, "SELECT COUNT(*) FROM flyway_schema_history"
                + " WHERE success = 1 AND type = 'SQL'")).isEqualTo(1);
    }

    private static List<String> appliedVersions(DataSource ds, String sql) throws Exception {
        java.util.ArrayList<String> versions = new java.util.ArrayList<>();
        try (var connection = ds.getConnection();
             var statement = connection.createStatement();
             var rs = statement.executeQuery(sql)) {
            while (rs.next()) {
                versions.add(rs.getString(1));
            }
        }
        return versions;
    }

    private static DataSource mysqlDatabase(String databaseName) throws Exception {
        String rootUrl = "jdbc:mysql://" + MYSQL.getHost() + ":" + MYSQL.getFirstMappedPort()
                + "/?allowPublicKeyRetrieval=true&useSSL=false";
        DataSource rootDs = MigrationTestSupport.dataSource(
                new com.mysql.cj.jdbc.Driver(), rootUrl, "root", MYSQL.getPassword());
        MigrationTestSupport.execute(rootDs, "CREATE DATABASE IF NOT EXISTS " + databaseName);
        String url = "jdbc:mysql://" + MYSQL.getHost() + ":" + MYSQL.getFirstMappedPort() + "/" + databaseName
                + "?allowPublicKeyRetrieval=true&useSSL=false";
        return MigrationTestSupport.dataSource(new com.mysql.cj.jdbc.Driver(), url, "root", MYSQL.getPassword());
    }

    private static DataSource postgresDatabase(String databaseName) throws Exception {
        DataSource adminDs = MigrationTestSupport.dataSource(
                new org.postgresql.Driver(), POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        MigrationTestSupport.execute(adminDs, "CREATE DATABASE " + databaseName);
        String url = "jdbc:postgresql://" + POSTGRES.getHost() + ":" + POSTGRES.getFirstMappedPort()
                + "/" + databaseName;
        return MigrationTestSupport.dataSource(
                new org.postgresql.Driver(), url, POSTGRES.getUsername(), POSTGRES.getPassword());
    }
}
