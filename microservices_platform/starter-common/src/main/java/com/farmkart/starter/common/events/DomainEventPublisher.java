package com.farmkart.starter.common.events;

import com.farmkart.contracts.events.FkEventHeaders;
import com.farmkart.starter.common.context.RequestContext;
import com.farmkart.starter.common.outbox.OutboxEventWriter;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.nio.charset.StandardCharsets;

/**
 * Publishes domain events, in one of two modes:
 *
 * <ul>
 *   <li><b>Outbox mode</b> (an {@link OutboxEventWriter} is present, i.e.
 *   {@code farmkart.outbox.enabled=true}): the event is stored in the
 *   {@code event_outbox} table inside the caller's transaction and the relay
 *   delivers it to Kafka. No ghost events, no lost events.</li>
 *   <li><b>Direct mode</b> (no outbox configured): the event is sent to Kafka
 *   after the surrounding transaction commits. This prevents ghost events on
 *   rollback, but an event can still be lost if the process dies between
 *   commit and send.</li>
 * </ul>
 *
 * <p>Both modes attach the {@code fk-event-version} and (when a request id is
 * on the MDC) {@code fk-correlation-id} record headers.</p>
 */
public class DomainEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(DomainEventPublisher.class);

    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final OutboxEventWriter outboxWriter;

    public DomainEventPublisher(KafkaTemplate<String, Object> kafkaTemplate) {
        this(kafkaTemplate, null);
    }

    public DomainEventPublisher(KafkaTemplate<String, Object> kafkaTemplate, OutboxEventWriter outboxWriter) {
        this.kafkaTemplate = kafkaTemplate;
        this.outboxWriter = outboxWriter;
    }

    /**
     * Publishes a domain event keyed by {@code partitionKey}. In outbox mode a
     * storage failure propagates and rolls back the business transaction; in
     * direct mode publish failures are logged but never fail the caller.
     */
    public void publish(String topic, String partitionKey, Object payload) {
        String correlationId = RequestContext.getRequestId();

        if (outboxWriter != null) {
            outboxWriter.write(topic, partitionKey, payload, correlationId);
            return;
        }

        ProducerRecord<String, Object> producerRecord =
                new ProducerRecord<>(topic, null, partitionKey, payload);
        producerRecord.headers().add(FkEventHeaders.EVENT_VERSION,
                FkEventHeaders.CURRENT_EVENT_VERSION.getBytes(StandardCharsets.UTF_8));
        if (correlationId != null) {
            producerRecord.headers().add(FkEventHeaders.CORRELATION_ID,
                    correlationId.getBytes(StandardCharsets.UTF_8));
        }

        Runnable send = () -> {
            try {
                kafkaTemplate.send(producerRecord)
                        .whenComplete((result, ex) -> {
                            if (ex != null) {
                                log.error("Failed to publish event topic={} key={}", topic, partitionKey, ex);
                            } else {
                                log.debug("Published event topic={} key={} offset={}",
                                        topic, partitionKey,
                                        result != null ? result.getRecordMetadata().offset() : null);
                            }
                        });
            } catch (Exception ex) {
                // send() itself can throw (e.g. broker unreachable past max.block.ms);
                // an event publish failure must never fail the business request.
                log.error("Failed to publish event topic={} key={}", topic, partitionKey, ex);
            }
        };

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send.run();
                }
            });
        } else {
            send.run();
        }
    }
}
