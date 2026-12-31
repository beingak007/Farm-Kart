package com.farmkart.agent.service.http;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

/**
 * The agent's single doorway to farm-kart-app's REST APIs: every call goes
 * through the timeout-configured {@code farmKartRestTemplate} and the
 * {@code farm-kart-api} circuit breaker. When the breaker is open, calls throw
 * {@code CallNotPermittedException} immediately; the tool executors' existing
 * catch-all turns that into their "service unavailable" tool answer, so the
 * agent degrades gracefully instead of hanging on a struggling backend.
 */
@Component
public class FarmKartApiClient {

    private final RestTemplate restTemplate;
    private final CircuitBreaker circuitBreaker;

    public FarmKartApiClient(@Qualifier("farmKartRestTemplate") RestTemplate restTemplate,
                             @Qualifier("farmKartCircuitBreaker") CircuitBreaker circuitBreaker) {
        this.restTemplate = restTemplate;
        this.circuitBreaker = circuitBreaker;
    }

    /** GET returning the raw JSON body (tool answers are passed through as text). */
    public String get(String url) {
        return circuitBreaker.executeSupplier(() -> restTemplate.getForObject(url, String.class));
    }

    /** Arbitrary exchange for non-GET tool calls (e.g. advisory POSTs). */
    public ResponseEntity<String> exchange(String url, HttpMethod method, HttpEntity<?> entity) {
        return circuitBreaker.executeSupplier(() -> restTemplate.exchange(url, method, entity, String.class));
    }
}
