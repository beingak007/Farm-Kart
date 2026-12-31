package com.farmkart.cloud.gateway.config;

import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.timelimiter.TimeLimiterConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.circuitbreaker.resilience4j.ReactiveResilience4JCircuitBreakerFactory;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JConfigBuilder;
import org.springframework.cloud.client.circuitbreaker.Customizer;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.core.publisher.Mono;

import java.time.Duration;

/**
 * Resilience defaults for the gateway's routes (ADR-0008).
 *
 * <p>The {@code CircuitBreaker} route filter fails over to
 * {@code /gateway-fallback} when a backend's error rate trips the breaker, so
 * a dead service answers instantly with 503 instead of making every caller
 * wait out the response timeout. The time limiter must cover the slowest
 * legitimate backend response: it is aligned with
 * {@code spring.cloud.gateway.httpclient.response-timeout} (Spring Cloud's
 * default would otherwise cut every call at 1 second).</p>
 *
 * <p>The {@link KeyResolver} buckets rate limiting per client IP. It trusts
 * {@code X-Forwarded-For} only when
 * {@code farmkart.gateway.trust-x-forwarded-for=true} (set it when, and only
 * when, a load balancer in front of the gateway writes that header): a client
 * talking straight to the gateway could otherwise spoof the header and rotate
 * rate-limit buckets at will (ADR-0010).</p>
 */
@Configuration
public class GatewayResilienceConfig {

    private static final int SLIDING_WINDOW_SIZE = 20;
    private static final float FAILURE_RATE_THRESHOLD = 50f;
    private static final Duration WAIT_IN_OPEN_STATE = Duration.ofSeconds(10);

    @Bean
    Customizer<ReactiveResilience4JCircuitBreakerFactory> gatewayCircuitBreakerDefaults(
            @Value("${farmkart.gateway.timeout.response-seconds:15}") long responseTimeoutSeconds) {
        return factory -> factory.configureDefault(id -> new Resilience4JConfigBuilder(id)
                .circuitBreakerConfig(CircuitBreakerConfig.custom()
                        .slidingWindowSize(SLIDING_WINDOW_SIZE)
                        .failureRateThreshold(FAILURE_RATE_THRESHOLD)
                        .waitDurationInOpenState(WAIT_IN_OPEN_STATE)
                        .build())
                .timeLimiterConfig(TimeLimiterConfig.custom()
                        .timeoutDuration(Duration.ofSeconds(responseTimeoutSeconds))
                        .build())
                .build());
    }

    /** Rate-limit bucket key: the remote address; first X-Forwarded-For hop only when trusted. */
    @Bean
    KeyResolver ipKeyResolver(
            @Value("${farmkart.gateway.trust-x-forwarded-for:false}") boolean trustForwardedFor) {
        return exchange -> {
            if (trustForwardedFor) {
                String forwarded = exchange.getRequest().getHeaders().getFirst("X-Forwarded-For");
                if (forwarded != null && !forwarded.isBlank()) {
                    return Mono.just(forwarded.split(",")[0].trim());
                }
            }
            var remoteAddress = exchange.getRequest().getRemoteAddress();
            return Mono.just(remoteAddress != null
                    ? remoteAddress.getAddress().getHostAddress()
                    : "unknown");
        };
    }
}
