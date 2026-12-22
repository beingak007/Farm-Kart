package com.farmkart.dbmigration;

import org.springframework.jdbc.datasource.SimpleDriverDataSource;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/** Small JDBC helpers shared by the migration flow tests. */
final class MigrationTestSupport {

    private MigrationTestSupport() {
    }

    static DataSource dataSource(Driver driver, String url, String user, String password) {
        return new SimpleDriverDataSource(driver, url, user, password);
    }

    /** True when the current catalog/schema of the connection holds the given table. */
    static boolean tableExists(DataSource dataSource, String table) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             ResultSet rs = connection.getMetaData()
                     .getTables(connection.getCatalog(), null, table, new String[] {"TABLE"})) {
            return rs.next();
        }
    }

    static long count(DataSource dataSource, String sql) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    static void execute(DataSource dataSource, String sql) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate(sql);
        }
    }
}
