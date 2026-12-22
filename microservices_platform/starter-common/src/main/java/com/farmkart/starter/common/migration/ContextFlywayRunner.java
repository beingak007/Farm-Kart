package com.farmkart.starter.common.migration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import javax.sql.DataSource;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Runs one Flyway migration per context against a single shared database, each
 * context with its own history table (ADR-0005 Stage 1a: logical separation of
 * schema evolution before any physical split).
 *
 * <p><b>Upgrade path</b>: environments migrated before the split hold one
 * combined {@code flyway_schema_history}. On first run, each context's history
 * table is seeded by copying that context's rows (matched by the versions of
 * the migration files in its classpath location) from the legacy table, so
 * nothing is ever re-applied and checksums keep validating. The legacy table is
 * left in place as an inert record. Fresh databases skip seeding entirely.
 *
 * <p>Seeding uses MySQL's {@code CREATE TABLE ... LIKE}; this runner is only
 * used for the shared MySQL database. Single-context databases (framework,
 * warehouse-app, notification, agent) keep plain Flyway with its default table.
 */
public class ContextFlywayRunner {

    private static final Logger log = LoggerFactory.getLogger(ContextFlywayRunner.class);
    private static final String LEGACY_HISTORY_TABLE = "flyway_schema_history";

    private final DataSource dataSource;
    private final List<FlywayContextDescriptor> contexts;

    public ContextFlywayRunner(DataSource dataSource, List<FlywayContextDescriptor> contexts) {
        this.dataSource = dataSource;
        this.contexts = List.copyOf(contexts);
    }

    /** Seeds per-context history tables from the legacy one if needed, then migrates every context. */
    public void run() {
        seedFromLegacyHistory();
        for (FlywayContextDescriptor context : contexts) {
            FlywayMigrationDefaults
                    .loadForContext(dataSource, context.historyTable(), context.location())
                    .migrate();
        }
    }

    private void seedFromLegacyHistory() {
        try (Connection connection = dataSource.getConnection()) {
            if (!tableExists(connection, LEGACY_HISTORY_TABLE)) {
                return;
            }
            for (FlywayContextDescriptor context : contexts) {
                if (tableExists(connection, context.historyTable())) {
                    continue;
                }
                List<String> versions = migrationVersionsIn(context.location());
                if (versions.isEmpty()) {
                    continue;
                }
                int copied = copyLegacyRows(connection, context, versions);
                log.info("Seeded {} from legacy {} ({} rows for context '{}')",
                        context.historyTable(), LEGACY_HISTORY_TABLE, copied, context.name());
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed to split legacy Flyway history per context", ex);
        }
    }

    private int copyLegacyRows(Connection connection, FlywayContextDescriptor context, List<String> versions)
            throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate(
                    "CREATE TABLE " + context.historyTable() + " LIKE " + LEGACY_HISTORY_TABLE);
        }
        String placeholders = String.join(",", versions.stream().map(v -> "?").toList());
        String copySql = "INSERT INTO " + context.historyTable()
                + " SELECT * FROM " + LEGACY_HISTORY_TABLE
                + " WHERE success = 1 AND version IN (" + placeholders + ")";
        try (PreparedStatement statement = connection.prepareStatement(copySql)) {
            for (int i = 0; i < versions.size(); i++) {
                statement.setString(i + 1, versions.get(i));
            }
            return statement.executeUpdate();
        }
    }

    private boolean tableExists(Connection connection, String table) throws SQLException {
        try (ResultSet rs = connection.getMetaData()
                .getTables(connection.getCatalog(), null, table, new String[] {"TABLE"})) {
            return rs.next();
        }
    }

    /**
     * Versions of the versioned migration files in a classpath location. Both
     * Flyway naming forms are recognised: {@code V<version>__<name>.sql} and the
     * nameless {@code V<version>.sql}.
     */
    public static List<String> migrationVersionsIn(String location) {
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        List<String> versions = new ArrayList<>();
        try {
            // classpath*: so the files are found whether they sit in a jar or a directory.
            String pattern = location.replaceFirst("^classpath:", "classpath*:") + "/V*.sql";
            Resource[] resources = resolver.getResources(pattern);
            for (Resource resource : resources) {
                String filename = resource.getFilename();
                if (filename == null || !filename.startsWith("V")) {
                    continue;
                }
                int separator = filename.indexOf("__");
                int end = separator > 1 ? separator : filename.length() - ".sql".length();
                if (end > 1) {
                    versions.add(filename.substring(1, end));
                }
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot list migrations in " + location, ex);
        }
        return versions;
    }
}
