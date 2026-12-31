package com.farmkart.market_price.service.ingestion;

import com.farmkart.market_price.service.config.MandiIngestionProperties;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.function.Supplier;

/**
 * HTTP client for the data.gov.in resource API, hardened with Resilience4j:
 * timeouts on every call, retry with backoff on transient faults (network,
 * 5xx), and a circuit breaker so a broken upstream fails fast instead of
 * stalling every sync. 4xx responses are not retried — a bad key or query
 * will not fix itself.
 */
@Component
public class AgmarknetClient {

    private final MandiIngestionProperties props;
    private final RestClient restClient;
    private final Retry retry;
    private final CircuitBreaker circuitBreaker;

    public AgmarknetClient(MandiIngestionProperties props) {
        this.props = props;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(props.connectTimeoutMs());
        requestFactory.setReadTimeout(props.readTimeoutMs());
        this.restClient = RestClient.builder()
                .baseUrl(props.baseUrl())
                .requestFactory(requestFactory)
                .build();
        this.retry = Retry.of("mandiDataGov", RetryConfig.custom()
                .maxAttempts(props.retryMaxAttempts())
                .waitDuration(Duration.ofMillis(props.retryBackoffMs()))
                .retryOnException(ex -> ex instanceof ResourceAccessException
                        || ex instanceof HttpServerErrorException)
                .build());
        this.circuitBreaker = CircuitBreaker.of("mandiDataGov", CircuitBreakerConfig.custom()
                .failureRateThreshold(50f)
                .slidingWindowSize(8)
                .minimumNumberOfCalls(4)
                .waitDurationInOpenState(Duration.ofMinutes(2))
                .build());
    }

    public DataGovMandiPage fetchPage(int offset, int limit) {
        Supplier<DataGovMandiPage> call = () -> restClient.get()
                .uri(builder -> builder.path("/resource/{resourceId}")
                        .queryParam("api-key", props.apiKey())
                        .queryParam("format", "json")
                        .queryParam("offset", offset)
                        .queryParam("limit", limit)
                        .build(props.resourceId()))
                .retrieve()
                .body(DataGovMandiPage.class);
        return retry.executeSupplier(circuitBreaker.decorateSupplier(call));
    }
}
