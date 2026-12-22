package com.farmkart.starter.common.outbox;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** The outbox gauges report the table counts, and -1 instead of breaking a scrape. */
class OutboxMetricsTest {

    @Test
    void gaugesReportPendingAndParkedCounts() throws Exception {
        DataSource dataSource = dataSourceCounting(7);
        SimpleMeterRegistry registry = new SimpleMeterRegistry();

        new OutboxMetrics(dataSource).bindTo(registry);

        assertThat(registry.get("farmkart.outbox.pending").gauge().value()).isEqualTo(7);
        assertThat(registry.get("farmkart.outbox.parked").gauge().value()).isEqualTo(7);
    }

    @Test
    void gaugeReportsMinusOneWhenTheQueryFails() throws Exception {
        DataSource dataSource = mock(DataSource.class);
        when(dataSource.getConnection()).thenThrow(new SQLException("db down"));
        SimpleMeterRegistry registry = new SimpleMeterRegistry();

        new OutboxMetrics(dataSource).bindTo(registry);

        assertThat(registry.get("farmkart.outbox.pending").gauge().value()).isEqualTo(-1);
    }

    private static DataSource dataSourceCounting(long count) throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        when(resultSet.next()).thenReturn(true);
        when(resultSet.getLong(1)).thenReturn(count);
        PreparedStatement statement = mock(PreparedStatement.class);
        when(statement.executeQuery()).thenReturn(resultSet);
        Connection connection = mock(Connection.class);
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        DataSource dataSource = mock(DataSource.class);
        when(dataSource.getConnection()).thenReturn(connection);
        return dataSource;
    }
}
