package com.farmkart.starter.common.outbox;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * Gauges over the {@code event_outbox} table (ADR-0009):
 *
 * <ul>
 *   <li>{@code farmkart.outbox.pending} — rows awaiting delivery to Kafka. A
 *   sustained rise means the relay is down or the broker is unreachable; this
 *   is the primary "events are silently piling up" alert signal.</li>
 *   <li>{@code farmkart.outbox.parked} — poison rows that exhausted the
 *   rehydration attempt cap and need an operator.</li>
 * </ul>
 *
 * <p>Each gauge runs one indexed COUNT per scrape; a metrics failure reports
 * {@code -1} rather than breaking the scrape.</p>
 */
public class OutboxMetrics implements MeterBinder {

    private static final Logger log = LoggerFactory.getLogger(OutboxMetrics.class);

    private static final String PENDING_SQL = "SELECT COUNT(*) FROM event_outbox"
            + " WHERE published_at IS NULL AND attempts < " + OutboxRelay.MAX_ATTEMPTS;
    private static final String PARKED_SQL = "SELECT COUNT(*) FROM event_outbox"
            + " WHERE published_at IS NULL AND attempts >= " + OutboxRelay.MAX_ATTEMPTS;

    private final DataSource dataSource;

    public OutboxMetrics(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void bindTo(MeterRegistry registry) {
        Gauge.builder("farmkart.outbox.pending", () -> count(PENDING_SQL))
                .description("Outbox rows not yet published to Kafka (-1 = metric query failed)")
                .register(registry);
        Gauge.builder("farmkart.outbox.parked", () -> count(PARKED_SQL))
                .description("Outbox rows parked after exhausting rehydration attempts (-1 = metric query failed)")
                .register(registry);
    }

    private double count(String sql) {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            resultSet.next();
            return resultSet.getLong(1);
        } catch (SQLException ex) {
            log.debug("Outbox gauge query failed", ex);
            return -1;
        }
    }
}
