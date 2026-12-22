package com.farmkart.starter.common.configuration;

import com.farmkart.starter.common.events.DomainEventPublisher;
import com.farmkart.starter.common.events.DurableEventGuard;
import com.farmkart.starter.common.events.KafkaCorrelationMdcInterceptor;
import com.farmkart.starter.common.events.ProcessedEventStore;
import com.farmkart.starter.common.outbox.FkOutboxAutoConfiguration;
import com.farmkart.starter.common.outbox.OutboxEventWriter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries;

@AutoConfiguration(after = FkOutboxAutoConfiguration.class)
@ConditionalOnClass(KafkaTemplate.class)
public class FkKafkaAutoConfiguration {

    private static final int MAX_DELIVERY_RETRIES = 3;
    private static final long INITIAL_RETRY_BACKOFF_MS = 1000L;
    private static final double RETRY_BACKOFF_MULTIPLIER = 2.0;

    /**
     * Domain event publisher. When the service enables the transactional
     * outbox, events are stored in the caller's transaction; otherwise they
     * are sent directly after commit.
     */
    @Bean
    @ConditionalOnMissingBean
    DomainEventPublisher domainEventPublisher(KafkaTemplate<String, Object> kafkaTemplate,
                                              ObjectProvider<OutboxEventWriter> outboxWriter) {
        return new DomainEventPublisher(kafkaTemplate, outboxWriter.getIfAvailable());
    }

    /**
     * Shared idempotency guard for Kafka consumers. Created only when the
     * service contributes a {@link ProcessedEventStore} over its own storage.
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnBean(ProcessedEventStore.class)
    DurableEventGuard durableEventGuard(ProcessedEventStore processedEventStore) {
        return new DurableEventGuard(processedEventStore);
    }

    /**
     * Applies the correlation-MDC interceptor to every Kafka listener container
     * factory, so consumer logs join up with the originating request
     * (ADR-0009). A post-processor rather than a custom factory: Boot's
     * auto-configured factory (with its error handler and deserializers) stays
     * exactly as it is.
     */
    @Bean
    static BeanPostProcessor fkKafkaContainerCustomizer() {
        return new BeanPostProcessor() {
            @Override
            @SuppressWarnings("unchecked")
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                if (bean instanceof ConcurrentKafkaListenerContainerFactory<?, ?> factory) {
                    ((ConcurrentKafkaListenerContainerFactory<Object, Object>) factory)
                            .setRecordInterceptor(new KafkaCorrelationMdcInterceptor());
                }
                return bean;
            }
        };
    }

    /**
     * Error handling for every {@code @KafkaListener}: failed deliveries are
     * retried with exponential backoff (1s, 2s, 4s), then the record is parked
     * on {@code <topic>.DLT} so the partition is never blocked by one bad
     * message. Deserialization failures (via {@code ErrorHandlingDeserializer})
     * skip the retries and go straight to the dead-letter topic.
     */
    @Bean
    @ConditionalOnMissingBean(CommonErrorHandler.class)
    DefaultErrorHandler kafkaListenerErrorHandler(KafkaTemplate<String, Object> kafkaTemplate) {
        // The ".DLT" suffix is the platform contract (ADR-0006): the companion
        // topics are provisioned with 14-day retention by init-topics.sh.
        // Spelled out because spring-kafka's default suffix has changed across
        // versions ("-dlt" here), which would park records on an unprovisioned,
        // default-retention topic (caught by KafkaDeadLetterRoutingTest).
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(kafkaTemplate,
                (record, ex) -> new org.apache.kafka.common.TopicPartition(
                        record.topic() + ".DLT", record.partition()));
        ExponentialBackOffWithMaxRetries backOff = new ExponentialBackOffWithMaxRetries(MAX_DELIVERY_RETRIES);
        backOff.setInitialInterval(INITIAL_RETRY_BACKOFF_MS);
        backOff.setMultiplier(RETRY_BACKOFF_MULTIPLIER);
        return new DefaultErrorHandler(recoverer, backOff);
    }
}
