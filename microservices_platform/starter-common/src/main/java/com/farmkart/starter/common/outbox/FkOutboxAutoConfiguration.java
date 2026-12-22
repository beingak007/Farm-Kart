package com.farmkart.starter.common.outbox;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;

import javax.sql.DataSource;

/**
 * Enables the transactional outbox when a service sets
 * {@code farmkart.outbox.enabled=true} and ships the {@code event_outbox}
 * table in its own Flyway migrations.
 *
 * <p>The {@link OutboxEventWriter} is picked up by
 * {@code DomainEventPublisher}, which then stores events in the caller's
 * transaction instead of sending them to Kafka directly; the
 * {@link OutboxRelay} polls the table and performs the actual sends.</p>
 */
@AutoConfiguration
@EnableScheduling
@ConditionalOnClass(KafkaTemplate.class)
@ConditionalOnProperty(prefix = "farmkart.outbox", name = "enabled", havingValue = "true")
public class FkOutboxAutoConfiguration {

    /** Transactional writer used by the domain event publisher. */
    @Bean
    @ConditionalOnMissingBean
    OutboxEventWriter outboxEventWriter(DataSource dataSource, ObjectMapper objectMapper) {
        return new OutboxEventWriter(dataSource, objectMapper);
    }

    /** Scheduled poller that delivers outbox rows to Kafka. */
    @Bean
    @ConditionalOnMissingBean
    OutboxRelay outboxRelay(DataSource dataSource, KafkaTemplate<String, Object> kafkaTemplate,
                            ObjectMapper objectMapper) {
        return new OutboxRelay(dataSource, kafkaTemplate, objectMapper);
    }

    /** Pending/parked gauges over the outbox table; active when Micrometer is present. */
    @Bean
    @ConditionalOnClass(name = "io.micrometer.core.instrument.MeterRegistry")
    @ConditionalOnMissingBean
    OutboxMetrics outboxMetrics(DataSource dataSource) {
        return new OutboxMetrics(dataSource);
    }
}
