package com.farmkart.agent.service.http;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;

class BearerTokenForwardingInterceptorTest {

    private final BearerTokenForwardingInterceptor interceptor = new BearerTokenForwardingInterceptor();

    @AfterEach
    void clearRequestContext() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void forwardsCallersBearerToken() throws IOException {
        MockHttpServletRequest incoming = new MockHttpServletRequest();
        incoming.addHeader(HttpHeaders.AUTHORIZATION, "Bearer caller-token");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(incoming));

        HttpRequest outgoing = execute();

        assertThat(outgoing.getHeaders().getFirst(HttpHeaders.AUTHORIZATION))
                .isEqualTo("Bearer caller-token");
    }

    @Test
    void sendsNoAuthorizationWithoutCallerContext() throws IOException {
        HttpRequest outgoing = execute();

        assertThat(outgoing.getHeaders().containsKey(HttpHeaders.AUTHORIZATION)).isFalse();
    }

    @Test
    void neverForwardsNonBearerSchemes() throws IOException {
        MockHttpServletRequest incoming = new MockHttpServletRequest();
        incoming.addHeader(HttpHeaders.AUTHORIZATION, "Basic dXNlcjpwYXNz");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(incoming));

        HttpRequest outgoing = execute();

        assertThat(outgoing.getHeaders().containsKey(HttpHeaders.AUTHORIZATION)).isFalse();
    }

    private HttpRequest execute() throws IOException {
        MockClientHttpRequest request = new MockClientHttpRequest(HttpMethod.GET, "http://farm-kart/api/v1/catalog");
        ClientHttpRequestExecution execution = mock(ClientHttpRequestExecution.class);
        interceptor.intercept(request, new byte[0], execution);
        org.mockito.Mockito.verify(execution).execute(any(), any());
        return request;
    }
}
