package com.farmkart.agent.service.http;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.io.IOException;

/**
 * Forwards the caller's {@code Authorization: Bearer ...} header to
 * farm-kart-app, so tool calls run on behalf of the authenticated user and
 * farm-kart-app enforces its own RBAC per user (ADR-0010). The agent holds no
 * credentials of its own; without a caller token the downstream call is
 * anonymous and farm-kart-app denies protected paths.
 *
 * <p>Only meant for the farm-kart client. Never attach it to the LLM client:
 * user tokens must not leave the platform.</p>
 *
 * <p>Relies on tool execution happening on the HTTP request thread (the chat
 * endpoint is synchronous). If tool execution ever moves to another thread,
 * the token must be captured before the hop.</p>
 */
public class BearerTokenForwardingInterceptor implements ClientHttpRequestInterceptor {

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body,
                                        ClientHttpRequestExecution execution) throws IOException {
        if (!request.getHeaders().containsKey(HttpHeaders.AUTHORIZATION)) {
            String token = currentAuthorizationHeader();
            if (token != null && token.startsWith("Bearer ")) {
                request.getHeaders().set(HttpHeaders.AUTHORIZATION, token);
            }
        }
        return execution.execute(request, body);
    }

    private String currentAuthorizationHeader() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes servletAttributes) {
            return servletAttributes.getRequest().getHeader(HttpHeaders.AUTHORIZATION);
        }
        return null;
    }
}
