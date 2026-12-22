package com.farmkart.starter.common.configuration;

import com.farmkart.contracts.events.FkEventHeaders;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ConcurrentMessageListenerContainer;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.listener.MessageListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.condition.EmbeddedKafkaCondition;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.ContainerTestUtils;
import org.springframework.kafka.test.utils.KafkaTestUtils;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Kafka integration test (Phase 10) of the platform's delivery guarantees
 * (ADR-0006, Phase 6) against a real embedded broker — no Docker needed:
 * a poison record is retried with backoff and then published to the
 * {@code .DLT} companion topic with its key and headers intact.
 *
 * <p>Exercises the actual {@link FkKafkaAutoConfiguration} error-handler bean,
 * not a lookalike.</p>
 */
@EmbeddedKafka(partitions = 1, topics = {
        KafkaDeadLetterRoutingTest.SOURCE_TOPIC,
        KafkaDeadLetterRoutingTest.SOURCE_TOPIC + ".DLT"})
class KafkaDeadLetterRoutingTest {

    static final String SOURCE_TOPIC = "fk.test.dlt-routing";
    /** 1 original delivery + the error handler's 3 retries. */
    private static final int EXPECTED_DELIVERIES = 4;

    @Test
    void poisonRecordIsRetriedThenParkedOnTheDltWithKeyAndHeaders() throws Exception {
        EmbeddedKafkaBroker broker = EmbeddedKafkaCondition.getBroker();

        Map<String, Object> producerProps = KafkaTestUtils.producerProps(broker);
        producerProps.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        producerProps.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        DefaultKafkaProducerFactory<String, Object> producerFactory =
                new DefaultKafkaProducerFactory<>(producerProps);
        KafkaTemplate<String, Object> template = new KafkaTemplate<>(producerFactory);

        DefaultErrorHandler errorHandler =
                new FkKafkaAutoConfiguration().kafkaListenerErrorHandler(template);

        Map<String, Object> consumerProps =
                KafkaTestUtils.consumerProps("dlt-routing-under-test", "false", broker);
        consumerProps.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        DefaultKafkaConsumerFactory<String, String> consumerFactory = new DefaultKafkaConsumerFactory<>(
                consumerProps, new StringDeserializer(), new StringDeserializer());

        AtomicInteger deliveries = new AtomicInteger();
        ContainerProperties containerProperties = new ContainerProperties(SOURCE_TOPIC);
        containerProperties.setMessageListener((MessageListener<String, String>) record -> {
            deliveries.incrementAndGet();
            throw new IllegalStateException("poison");
        });
        ConcurrentMessageListenerContainer<String, String> container =
                new ConcurrentMessageListenerContainer<>(consumerFactory, containerProperties);
        container.setCommonErrorHandler(errorHandler);
        container.start();
        try {
            ContainerTestUtils.waitForAssignment(container, 1);

            ProducerRecord<String, Object> poison =
                    new ProducerRecord<>(SOURCE_TOPIC, "order-42", "poison-payload");
            poison.headers().add(FkEventHeaders.CORRELATION_ID,
                    "corr-123".getBytes(StandardCharsets.UTF_8));
            template.send(poison).get(10, TimeUnit.SECONDS);

            Map<String, Object> dltReaderProps =
                    KafkaTestUtils.consumerProps("dlt-routing-reader", "true", broker);
            DefaultKafkaConsumerFactory<String, String> dltReaderFactory = new DefaultKafkaConsumerFactory<>(
                    dltReaderProps, new StringDeserializer(), new StringDeserializer());
            try (Consumer<String, String> dltReader = dltReaderFactory.createConsumer()) {
                broker.consumeFromAnEmbeddedTopic(dltReader, SOURCE_TOPIC + ".DLT");
                ConsumerRecord<String, String> parked = KafkaTestUtils.getSingleRecord(
                        dltReader, SOURCE_TOPIC + ".DLT", Duration.ofSeconds(30));

                assertThat(parked.key()).isEqualTo("order-42");
                assertThat(parked.value()).isEqualTo("poison-payload");
                assertThat(parked.headers().lastHeader(FkEventHeaders.CORRELATION_ID).value())
                        .isEqualTo("corr-123".getBytes(StandardCharsets.UTF_8));
                assertThat(parked.headers().lastHeader(KafkaHeaders.DLT_ORIGINAL_TOPIC)).isNotNull();
            }

            assertThat(deliveries.get()).isEqualTo(EXPECTED_DELIVERIES);
        } finally {
            container.stop();
            producerFactory.destroy();
        }
    }
}
