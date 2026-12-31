package com.farmkart.dbmigration;

import com.farmkart.contracts.events.FkEventHeaders;
import com.farmkart.starter.common.migration.FlywayMigrationDefaults;
import com.farmkart.starter.common.outbox.OutboxEventWriter;
import com.farmkart.starter.common.outbox.OutboxRelay;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Proves the transactional outbox flow (FARM-026 / ADR-0006) against a real
 * MySQL 8: writer inserts, relay claims-and-publishes with event headers,
 * transient Kafka failures retry without attempt bumps, and poison rows are
 * parked instead of blocking the batch.
 */
@Testcontainers(disabledWithoutDocker = true)
class OutboxFlowTest {

    /** Lives under com.farmkart so the relay's trusted-package check accepts it. */
    public record SampleEvent(String name, Instant at) {
    }

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0");

    @Test
    void writerThenRelayPublishesWithHeadersAndMarksRowPublished() throws Exception {
        DataSource ds = databaseDataSource("outbox_happy");
        migrateCoreContext(ds);
        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();

        new OutboxEventWriter(ds, mapper).write("farmkart.order.created", "42",
                new SampleEvent("first", Instant.parse("2026-12-22T10:00:00Z")), "corr-123");
        assertThat(pendingRows(ds)).isEqualTo(1);

        KafkaTemplate<String, Object> kafka = mockKafka();
        CompletableFuture<SendResult<String, Object>> ok = CompletableFuture.completedFuture(null);
        when(kafka.send(any(ProducerRecord.class))).thenReturn(ok);

        new OutboxRelay(ds, kafka, mapper).flush();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<ProducerRecord<String, Object>> captor =
                ArgumentCaptor.forClass((Class) ProducerRecord.class);
        verify(kafka).send(captor.capture());
        ProducerRecord<String, Object> sent = captor.getValue();
        assertThat(sent.topic()).isEqualTo("farmkart.order.created");
        assertThat(sent.key()).isEqualTo("42");
        assertThat(sent.value()).isInstanceOf(SampleEvent.class);
        assertThat(((SampleEvent) sent.value()).name()).isEqualTo("first");
        assertThat(((SampleEvent) sent.value()).at()).isEqualTo(Instant.parse("2026-12-22T10:00:00Z"));
        assertThat(header(sent, FkEventHeaders.EVENT_VERSION)).isEqualTo(FkEventHeaders.CURRENT_EVENT_VERSION);
        assertThat(header(sent, FkEventHeaders.CORRELATION_ID)).isEqualTo("corr-123");

        assertThat(pendingRows(ds)).isZero();
        assertThat(MigrationTestSupport.count(ds,
                "SELECT COUNT(*) FROM event_outbox WHERE published_at IS NOT NULL")).isEqualTo(1);
    }

    @Test
    void transientSendFailureKeepsRowPendingWithoutBumpingAttempts() throws Exception {
        DataSource ds = databaseDataSource("outbox_transient");
        migrateCoreContext(ds);
        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();

        new OutboxEventWriter(ds, mapper).write("farmkart.order.created", "7",
                new SampleEvent("retry-me", Instant.now()), null);

        KafkaTemplate<String, Object> kafka = mockKafka();
        CompletableFuture<SendResult<String, Object>> broken =
                CompletableFuture.failedFuture(new RuntimeException("broker down"));
        when(kafka.send(any(ProducerRecord.class))).thenReturn(broken);

        new OutboxRelay(ds, kafka, mapper).flush();

        assertThat(pendingRows(ds)).isEqualTo(1);
        assertThat(MigrationTestSupport.count(ds,
                "SELECT COUNT(*) FROM event_outbox WHERE attempts = 0")).isEqualTo(1);
    }

    @Test
    void untrustedPayloadTypeIsNeverSentAndAccruesAttempts() throws Exception {
        DataSource ds = databaseDataSource("outbox_poison");
        migrateCoreContext(ds);
        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();

        MigrationTestSupport.execute(ds, "INSERT INTO event_outbox"
                + " (topic, partition_key, payload_type, payload, created_at)"
                + " VALUES ('farmkart.order.created', 'k', 'java.lang.String', '\"x\"', NOW(6))");

        KafkaTemplate<String, Object> kafka = mockKafka();
        new OutboxRelay(ds, kafka, mapper).flush();

        verify(kafka, never()).send(any(ProducerRecord.class));
        assertThat(pendingRows(ds)).isEqualTo(1);
        assertThat(MigrationTestSupport.count(ds,
                "SELECT COUNT(*) FROM event_outbox WHERE attempts = 1 AND last_error IS NOT NULL"))
                .isEqualTo(1);
    }

    @SuppressWarnings("unchecked")
    private static KafkaTemplate<String, Object> mockKafka() {
        return mock(KafkaTemplate.class);
    }

    private static void migrateCoreContext(DataSource ds) {
        FlywayMigrationDefaults
                .loadForContext(ds, "flyway_schema_history_core", "classpath:db/migration/mysql/farmkart_main/core")
                .migrate();
    }

    private static long pendingRows(DataSource ds) throws Exception {
        return MigrationTestSupport.count(ds, "SELECT COUNT(*) FROM event_outbox WHERE published_at IS NULL");
    }

    private static String header(ProducerRecord<String, Object> sent, String name) {
        return new String(sent.headers().lastHeader(name).value(), StandardCharsets.UTF_8);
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
