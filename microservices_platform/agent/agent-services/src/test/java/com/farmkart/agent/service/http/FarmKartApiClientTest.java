package com.farmkart.agent.service.http;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The agent's farm-kart edge must degrade fast: once the breaker opens, calls
 * fail immediately (the executors turn that into their "service unavailable"
 * tool answer) instead of each waiting out the HTTP timeout.
 */
class FarmKartApiClientTest {

    private static CircuitBreaker smallWindowBreaker() {
        return CircuitBreaker.of("test", CircuitBreakerConfig.custom()
                .slidingWindowSize(4)
                .minimumNumberOfCalls(4)
                .failureRateThreshold(50f)
                .build());
    }

    @Test
    void passesThroughSuccessfulResponses() {
        RestTemplate rest = mock(RestTemplate.class);
        when(rest.getForObject(anyString(), eq(String.class))).thenReturn("{\"ok\":true}");

        FarmKartApiClient client = new FarmKartApiClient(rest, smallWindowBreaker());

        assertThat(client.get("http://farm-kart/api")).isEqualTo("{\"ok\":true}");
    }

    @Test
    void opensAfterRepeatedFailuresAndFailsFastWithoutCallingBackend() {
        RestTemplate rest = mock(RestTemplate.class);
        when(rest.getForObject(anyString(), eq(String.class)))
                .thenThrow(new RestClientException("connection refused"));

        FarmKartApiClient client = new FarmKartApiClient(rest, smallWindowBreaker());

        for (int i = 0; i < 4; i++) {
            assertThatThrownBy(() -> client.get("http://farm-kart/api"))
                    .isInstanceOf(RestClientException.class);
        }

        // Window full, failure rate 100% → open: the 5th call must not reach the backend.
        assertThatThrownBy(() -> client.get("http://farm-kart/api"))
                .isInstanceOf(CallNotPermittedException.class);
        verify(rest, times(4)).getForObject(anyString(), eq(String.class));
    }
}
