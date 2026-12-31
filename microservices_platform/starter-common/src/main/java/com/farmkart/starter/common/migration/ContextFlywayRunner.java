package com.farmkart.starter.common.migration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Runs ONE Flyway migration over a shared database from the flat central
 * location (the db-migration module), using Flyway's default history table.
 *
 * <p><b>Upgrade path</b> — reverse of the former per-context split (ADR-0005):
 * environments migrated during the split era hold one history table per
 * context ({@code flyway_schema_history_core}, {@code ..._farmer}, ...). On
 * first run their rows are merged back into the combined
 * {@code flyway_schema_history}, matched by version, so nothing is ever
 * re-applied and checksums keep validating. The per-context tables are left in
 * place as an inert record. Fresh databases skip merging entirely.
 *
 * <p>The merge uses MySQL syntax ({@code CREATE TABLE ... LIKE}); services with
 * their own keyspace (notification, agent, framework, warehouse-app) keep plain
 * Flyway over their module's own migration folder.
 */
public class ContextFlywayRunner {

    private static final Logger log = LoggerFactory.getLogger(ContextFlywayRunner.class);
    private static final String COMBINED_HISTORY_TABLE = "flyway_schema_history";

    private final DataSource dataSource;
    private final String location;
    private final List<String> legacyContextTables;

    /**
     * @param location            flat classpath location of every migration of this database
     * @param legacyContextTables per-context history tables of the split era, merged on sight
     */
    public ContextFlywayRunner(DataSource dataSource, String location, List<String> legacyContextTables) {
        this.dataSource = dataSource;
        this.location = location;
        this.legacyContextTables = List.copyOf(legacyContextTables);
    }

    /** Merges any split-era context histories into the combined table, then migrates once. */
    public void run() {
        mergeLegacyContextHistories();
        FlywayMigrationDefaults.load(dataSource, location).migrate();
    }

    private void mergeLegacyContextHistories() {
        try (Connection connection = dataSource.getConnection()) {
            List<String> present = new ArrayList<>();
            for (String table : legacyContextTables) {
                if (tableExists(connection, table)) {
                    present.add(table);
                }
            }
            if (present.isEmpty()) {
                return;
            }
            if (!tableExists(connection, COMBINED_HISTORY_TABLE)) {
                try (Statement statement = connection.createStatement()) {
                    statement.executeUpdate(
                            "CREATE TABLE " + COMBINED_HISTORY_TABLE + " LIKE " + present.get(0));
                }
            }
            for (String table : present) {
                int copied = copyMissingRows(connection, table);
                if (copied > 0) {
                    log.info("Merged {} rows from {} into {}", copied, table, COMBINED_HISTORY_TABLE);
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed to merge per-context Flyway histories", ex);
        }
    }

    /** Copies applied rows whose version the combined table does not know yet. */
    private int copyMissingRows(Connection connection, String contextTable) throws SQLException {
        String sql = "INSERT INTO " + COMBINED_HISTORY_TABLE
                + " (installed_rank, version, description, type, script, checksum,"
                + "  installed_by, installed_on, execution_time, success)"
                + " SELECT (SELECT COALESCE(MAX(installed_rank), 0) FROM"
                + "           (SELECT installed_rank FROM " + COMBINED_HISTORY_TABLE + ") ranks)"
                + "        + ROW_NUMBER() OVER (ORDER BY installed_on, version),"
                + "        version, description, type, script, checksum,"
                + "        installed_by, installed_on, execution_time, success"
                + " FROM " + contextTable
                + " WHERE success = 1 AND version IS NOT NULL"
                + "   AND version NOT IN (SELECT version FROM"
                + "         (SELECT version FROM " + COMBINED_HISTORY_TABLE
                + "          WHERE version IS NOT NULL) known)";
        try (Statement statement = connection.createStatement()) {
            return statement.executeUpdate(sql);
        }
    }

    private boolean tableExists(Connection connection, String table) throws SQLException {
        try (ResultSet rs = connection.getMetaData()
                .getTables(connection.getCatalog(), null, table, new String[] {"TABLE"})) {
            return rs.next();
        }
    }
}
