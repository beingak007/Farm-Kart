package com.farmkart.starter.common.events;

import com.farmkart.contracts.events.FkEventHeaders;
import com.farmkart.starter.common.context.RequestContext;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Consumer logs must carry the originating request's correlation id and never
 * leak it into the next record on the same listener thread.
 */
class KafkaCorrelationMdcInterceptorTest {

    private final KafkaCorrelationMdcInterceptor interceptor = new KafkaCorrelationMdcInterceptor();

    @AfterEach
    void cleanMdc() {
        MDC.clear();
    }

    @Test
    void restoresCorrelationHeaderIntoMdcAndClearsItAfterTheRecord() {
        ConsumerRecord<Object, Object> consumerRecord =
                new ConsumerRecord<>("farmkart.order.created", 0, 0, "42", "{}");
        consumerRecord.headers().add(FkEventHeaders.CORRELATION_ID,
                "req-123".getBytes(StandardCharsets.UTF_8));

        interceptor.intercept(consumerRecord, null);
        assertThat(MDC.get(RequestContext.REQUEST_ID_KEY)).isEqualTo("req-123");

        interceptor.afterRecord(consumerRecord, null);
        assertThat(MDC.get(RequestContext.REQUEST_ID_KEY)).isNull();
    }

    @Test
    void leavesMdcUntouchedWhenTheHeaderIsAbsent() {
        ConsumerRecord<Object, Object> consumerRecord =
                new ConsumerRecord<>("farmkart.order.created", 0, 0, "42", "{}");

        interceptor.intercept(consumerRecord, null);

        assertThat(MDC.get(RequestContext.REQUEST_ID_KEY)).isNull();
    }
}
