package com.farmkart.starter.common.events;

import com.farmkart.contracts.events.FkEventHeaders;
import com.farmkart.starter.common.context.RequestContext;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.MDC;
import org.springframework.kafka.listener.RecordInterceptor;

import java.nio.charset.StandardCharsets;

/**
 * Restores the {@code fk-correlation-id} record header into the SLF4J MDC for
 * the duration of each listener invocation, so a consumer's logs carry the
 * same {@code requestId} as the HTTP request that caused the event — one id
 * follows a user action across services (ADR-0009).
 */
public class KafkaCorrelationMdcInterceptor implements RecordInterceptor<Object, Object> {

    @Override
    public ConsumerRecord<Object, Object> intercept(ConsumerRecord<Object, Object> consumerRecord,
                                                    Consumer<Object, Object> consumer) {
        Header header = consumerRecord.headers().lastHeader(FkEventHeaders.CORRELATION_ID);
        if (header != null && header.value() != null && header.value().length > 0) {
            MDC.put(RequestContext.REQUEST_ID_KEY, new String(header.value(), StandardCharsets.UTF_8));
        }
        return consumerRecord;
    }

    @Override
    public void afterRecord(ConsumerRecord<Object, Object> consumerRecord, Consumer<Object, Object> consumer) {
        MDC.remove(RequestContext.REQUEST_ID_KEY);
    }
}
