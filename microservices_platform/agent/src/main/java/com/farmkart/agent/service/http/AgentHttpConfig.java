package com.farmkart.agent.service.http;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.micrometer.tagged.TaggedCircuitBreakerMetrics;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;

/**
 * HTTP clients for the agent's two sync edges, each with explicit connect/read
 * timeouts and a circuit breaker (ADR-0006: no sync edge without timeouts, a
 * breaker and a fallback):
 *
 * <ul>
 *   <li><b>farm-kart-app REST APIs</b> — short, interactive tool calls. The
 *   executors' catch-all already degrades to a tool-level "service unavailable"
 *   answer, which doubles as the breaker fallback (an open breaker fails the
 *   call instantly instead of tying up a thread for the timeout).</li>
 *   <li><b>LLM provider</b> — long generation calls get a generous read
 *   timeout but still a bounded one, plus their own breaker so a dead provider
 *   fails fast instead of queueing agent requests.</li>
 * </ul>
 */
@Configuration
public class AgentHttpConfig {

    private static final int SLIDING_WINDOW_SIZE = 10;
    private static final float FAILURE_RATE_THRESHOLD = 50f;
    private static final Duration WAIT_IN_OPEN_STATE = Duration.ofSeconds(10);
    private static final int PERMITTED_CALLS_HALF_OPEN = 2;

    /**
     * Client for farm-kart-app tool calls: fail fast, the agent must stay
     * responsive. Forwards the caller's bearer token so farm-kart-app
     * authorizes each tool call as the real user (ADR-0010).
     */
    @Bean
    RestTemplate farmKartRestTemplate(
            RestTemplateBuilder builder,
            @Value("${farmkart.agent.http.farmkart.connect-timeout-ms:2000}") long connectTimeoutMs,
            @Value("${farmkart.agent.http.farmkart.read-timeout-ms:5000}") long readTimeoutMs) {
        return builder
                .connectTimeout(Duration.ofMillis(connectTimeoutMs))
                .readTimeout(Duration.ofMillis(readTimeoutMs))
                .additionalInterceptors(new BearerTokenForwardingInterceptor())
                .build();
    }

    /** Client for the LLM provider: generation is slow, but never unbounded. */
    @Bean
    RestTemplate llmRestTemplate(
            RestTemplateBuilder builder,
            @Value("${farmkart.agent.http.llm.connect-timeout-ms:5000}") long connectTimeoutMs,
            @Value("${farmkart.agent.http.llm.read-timeout-ms:60000}") long readTimeoutMs) {
        return builder
                .connectTimeout(Duration.ofMillis(connectTimeoutMs))
                .readTimeout(Duration.ofMillis(readTimeoutMs))
                .build();
    }

    /** Registry holding the agent's breakers, so their state is observable as one group. */
    @Bean
    CircuitBreakerRegistry agentCircuitBreakerRegistry() {
        return CircuitBreakerRegistry.of(defaultBreakerConfig());
    }

    /** Breaker for the farm-kart-app edge, consumed by {@link FarmKartApiClient}. */
    @Bean
    CircuitBreaker farmKartCircuitBreaker(CircuitBreakerRegistry agentCircuitBreakerRegistry) {
        return agentCircuitBreakerRegistry.circuitBreaker("farm-kart-api");
    }

    /** Breaker for the LLM provider edge. */
    @Bean
    CircuitBreaker llmCircuitBreaker(CircuitBreakerRegistry agentCircuitBreakerRegistry) {
        return agentCircuitBreakerRegistry.circuitBreaker("llm-provider");
    }

    /** Publishes resilience4j_circuitbreaker_* metrics for the agent's breakers (ADR-0009). */
    @Bean
    TaggedCircuitBreakerMetrics agentCircuitBreakerMetrics(CircuitBreakerRegistry agentCircuitBreakerRegistry) {
        return TaggedCircuitBreakerMetrics.ofCircuitBreakerRegistry(agentCircuitBreakerRegistry);
    }

    private static CircuitBreakerConfig defaultBreakerConfig() {
        return CircuitBreakerConfig.custom()
                .slidingWindowSize(SLIDING_WINDOW_SIZE)
                .failureRateThreshold(FAILURE_RATE_THRESHOLD)
                .waitDurationInOpenState(WAIT_IN_OPEN_STATE)
                .permittedNumberOfCallsInHalfOpenState(PERMITTED_CALLS_HALF_OPEN)
                .build();
    }
}
