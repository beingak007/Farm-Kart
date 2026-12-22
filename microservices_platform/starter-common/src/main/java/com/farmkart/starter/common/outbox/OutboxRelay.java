package com.farmkart.starter.common.outbox;

import com.farmkart.contracts.events.FkEventHeaders;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Polls the {@code event_outbox} table and publishes pending rows to Kafka.
 *
 * <p>Rows are claimed with {@code FOR UPDATE SKIP LOCKED}, so multiple
 * instances of the same service can run the relay concurrently without
 * double-claiming. Delivery is at-least-once: a crash between the Kafka send
 * and the mark-published update replays the row, which is why every consumer
 * must stay idempotent.</p>
 *
 * <p>Failure handling distinguishes two cases: a Kafka send failure is treated
 * as transient and stops the current batch (the next poll retries, preserving
 * per-key ordering), while a row that cannot be rehydrated (unknown or
 * untrusted payload type, malformed JSON) is deterministic poison and only
 * retried up to the attempt cap, after which it stays parked in the table with
 * {@code last_error} set for operators to inspect.</p>
 */
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    /** Rehydration attempts after which a poison row is no longer selected (read by {@link OutboxMetrics}). */
    static final int MAX_ATTEMPTS = 10;
    private static final int BATCH_SIZE = 100;
    private static final long SEND_TIMEOUT_SECONDS = 10;
    private static final int PURGE_RETENTION_DAYS = 7;
    private static final int MAX_ERROR_LENGTH = 500;

    /** Only event classes under this package are ever instantiated from stored type names. */
    private static final String TRUSTED_PAYLOAD_PACKAGE = "com.farmkart.";

    private static final String SELECT_SQL = "SELECT id, topic, partition_key, payload_type, payload, correlation_id"
            + " FROM event_outbox WHERE published_at IS NULL AND attempts < " + MAX_ATTEMPTS
            + " ORDER BY id LIMIT " + BATCH_SIZE + " FOR UPDATE SKIP LOCKED";
    private static final String MARK_PUBLISHED_SQL = "UPDATE event_outbox SET published_at = ? WHERE id = ?";
    private static final String MARK_FAILED_SQL =
            "UPDATE event_outbox SET attempts = attempts + 1, last_error = ? WHERE id = ?";
    private static final String PURGE_SQL =
            "DELETE FROM event_outbox WHERE published_at IS NOT NULL AND published_at < ?";

    private final DataSource dataSource;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public OutboxRelay(DataSource dataSource, KafkaTemplate<String, Object> kafkaTemplate,
                       ObjectMapper objectMapper) {
        this.dataSource = dataSource;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * Claims a batch of unpublished rows and delivers them to Kafka. Invoked by
     * the scheduler; safe to call directly in tests.
     */
    @Scheduled(fixedDelayString = "${farmkart.outbox.poll-interval-ms:500}")
    public void flush() {
        try (Connection connection = dataSource.getConnection()) {
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                flushBatch(connection);
                connection.commit();
            } catch (Exception ex) {
                connection.rollback();
                throw ex;
            } finally {
                connection.setAutoCommit(previousAutoCommit);
            }
        } catch (Exception ex) {
            log.error("Outbox flush failed", ex);
        }
    }

    /**
     * Deletes rows that were published longer than the retention window ago.
     */
    @Scheduled(fixedDelayString = "${farmkart.outbox.purge-interval-ms:3600000}")
    public void purgePublished() {
        Instant cutoff = Instant.now().minus(PURGE_RETENTION_DAYS, ChronoUnit.DAYS);
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(PURGE_SQL)) {
            statement.setTimestamp(1, Timestamp.from(cutoff));
            int purged = statement.executeUpdate();
            if (purged > 0) {
                log.info("Purged {} published outbox rows older than {} days", purged, PURGE_RETENTION_DAYS);
            }
        } catch (SQLException ex) {
            log.error("Outbox purge failed", ex);
        }
    }

    private void flushBatch(Connection connection) throws SQLException {
        List<OutboxRow> rows = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(SELECT_SQL);
             ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                rows.add(new OutboxRow(
                        resultSet.getLong("id"),
                        resultSet.getString("topic"),
                        resultSet.getString("partition_key"),
                        resultSet.getString("payload_type"),
                        resultSet.getString("payload"),
                        resultSet.getString("correlation_id")));
            }
        }
        for (OutboxRow row : rows) {
            Object payload;
            try {
                payload = rehydrate(row);
            } catch (Exception ex) {
                log.error("Outbox row {} (topic {}) cannot be rehydrated; attempt capped at {}",
                        row.id(), row.topic(), MAX_ATTEMPTS, ex);
                markFailed(connection, row.id(), ex);
                continue;
            }
            try {
                kafkaTemplate.send(toRecord(row, payload)).get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
                markPublished(connection, row.id());
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception ex) {
                // Transient broker trouble affects every later row too: stop the
                // batch without touching attempts; the next poll retries in
                // order, so per-key ordering is preserved.
                log.warn("Outbox publish failed for row {} (topic {}); retrying on next poll",
                        row.id(), row.topic(), ex);
                return;
            }
        }
    }

    private Object rehydrate(OutboxRow row) throws Exception {
        if (row.payloadType() == null || !row.payloadType().startsWith(TRUSTED_PAYLOAD_PACKAGE)) {
            throw new IllegalStateException("Refusing to load untrusted payload type " + row.payloadType());
        }
        Class<?> type = Class.forName(row.payloadType());
        return objectMapper.readValue(row.payload(), type);
    }

    private ProducerRecord<String, Object> toRecord(OutboxRow row, Object payload) {
        ProducerRecord<String, Object> producerRecord =
                new ProducerRecord<>(row.topic(), null, row.partitionKey(), payload);
        producerRecord.headers().add(FkEventHeaders.EVENT_VERSION,
                FkEventHeaders.CURRENT_EVENT_VERSION.getBytes(StandardCharsets.UTF_8));
        if (row.correlationId() != null) {
            producerRecord.headers().add(FkEventHeaders.CORRELATION_ID,
                    row.correlationId().getBytes(StandardCharsets.UTF_8));
        }
        return producerRecord;
    }

    private void markPublished(Connection connection, long id) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(MARK_PUBLISHED_SQL)) {
            statement.setTimestamp(1, Timestamp.from(Instant.now()));
            statement.setLong(2, id);
            statement.executeUpdate();
        }
    }

    private void markFailed(Connection connection, long id, Exception cause) throws SQLException {
        String message = cause.toString();
        if (message.length() > MAX_ERROR_LENGTH) {
            message = message.substring(0, MAX_ERROR_LENGTH);
        }
        try (PreparedStatement statement = connection.prepareStatement(MARK_FAILED_SQL)) {
            statement.setString(1, message);
            statement.setLong(2, id);
            statement.executeUpdate();
        }
    }

    private record OutboxRow(long id, String topic, String partitionKey, String payloadType,
                             String payload, String correlationId) {
    }
}
