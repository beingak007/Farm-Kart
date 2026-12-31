package com.farmkart.cloud.gateway.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.Map;

/**
 * Target of the routes' CircuitBreaker filter: answers immediately with 503
 * when a backend's breaker is open, in the platform's error envelope shape.
 */
@RestController
public class GatewayFallbackController {

    /** Uniform fast-fail response for any route whose breaker is open. */
    @RequestMapping("/gateway-fallback")
    public Mono<ResponseEntity<Map<String, Object>>> fallback() {
        return Mono.just(ResponseEntity
                .status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of(
                        "success", false,
                        "error", Map.of(
                                "code", "SERVICE_UNAVAILABLE",
                                "message", "The upstream service is temporarily unavailable. Please retry shortly."),
                        "timestamp", Instant.now().toString())));
    }

    /**
     * Target of the actuator-blocking routes (ADR-0010): internal management
     * endpoints are never served through the public edge. Answers 404 rather
     * than 403 so the paths' existence is not confirmed to outsiders.
     */
    @RequestMapping("/gateway-denied")
    public Mono<ResponseEntity<Map<String, Object>>> denied() {
        return Mono.just(ResponseEntity
                .status(HttpStatus.NOT_FOUND)
                .body(Map.of(
                        "success", false,
                        "error", Map.of(
                                "code", "NOT_FOUND",
                                "message", "The requested resource does not exist."),
                        "timestamp", Instant.now().toString())));
    }
}
