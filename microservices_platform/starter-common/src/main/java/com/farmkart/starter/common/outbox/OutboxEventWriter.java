package com.farmkart.starter.common.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.datasource.DataSourceUtils;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;

/**
 * Writes domain events into the {@code event_outbox} table inside the caller's
 * database transaction, making the business state change and the event
 * atomically consistent (transactional outbox pattern). The {@link OutboxRelay}
 * delivers the rows to Kafka afterwards.
 *
 * <p>Unlike the fire-and-forget direct publish mode, a failure to persist the
 * outbox row propagates and rolls back the business transaction: losing the
 * event silently would defeat the purpose of the pattern.</p>
 */
public class OutboxEventWriter {

    private static final String INSERT_SQL = """
            INSERT INTO event_outbox
              (topic, partition_key, payload_type, payload, correlation_id, created_at)
            VALUES (?, ?, ?, ?, ?, ?)""";

    private final DataSource dataSource;
    private final ObjectMapper objectMapper;

    public OutboxEventWriter(DataSource dataSource, ObjectMapper objectMapper) {
        this.dataSource = dataSource;
        this.objectMapper = objectMapper;
    }

    /**
     * Persists the event in the outbox. The insert joins the active
     * Spring-managed transaction, so a rollback of the business change also
     * discards the event.
     */
    public void write(String topic, String partitionKey, Object payload, String correlationId) {
        String json;
        try {
            json = objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialize outbox event for topic " + topic, ex);
        }
        Connection connection = DataSourceUtils.getConnection(dataSource);
        try (PreparedStatement statement = connection.prepareStatement(INSERT_SQL)) {
            int index = 0;
            statement.setString(++index, topic);
            statement.setString(++index, partitionKey);
            statement.setString(++index, payload.getClass().getName());
            statement.setString(++index, json);
            statement.setString(++index, correlationId);
            statement.setTimestamp(++index, Timestamp.from(Instant.now()));
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Could not write outbox event for topic " + topic, ex);
        } finally {
            DataSourceUtils.releaseConnection(connection, dataSource);
        }
    }
}
