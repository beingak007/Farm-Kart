package com.farmkart.security.rest.controller;

import com.farmkart.client.enums.UserRole;
import com.farmkart.common.rest.exception.GlobalExceptionHandler;
import com.farmkart.security.client.dto.AuthTokenResponse;
import com.farmkart.security.service.auth.AuthService;
import com.farmkart.security.service.auth.OAuthService;
import com.farmkart.starter.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * API contract tests for the public auth API (Phase 10): status codes, the
 * {@code ApiResponse} envelope shape, and bean-validation behavior. These pin
 * what external clients depend on — a change that breaks them is a breaking
 * API change and needs a migration strategy (transformation brief, critical
 * rules).
 */
class AuthControllerContractTest {

    private AuthService authService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        authService = mock(AuthService.class);
        OAuthService oauthService = mock(OAuthService.class);
        mvc = MockMvcBuilders.standaloneSetup(new AuthController(authService, oauthService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void loginReturnsTheTokenEnvelope() throws Exception {
        when(authService.login(any())).thenReturn(
                new AuthTokenResponse("access-jwt", "refresh-token", 7L, UserRole.VENDOR, false));

        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"raj@example.com\",\"password\":\"SecurePass123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accessToken").value("access-jwt"))
                .andExpect(jsonPath("$.data.refreshToken").value("refresh-token"))
                .andExpect(jsonPath("$.data.userId").value(7))
                .andExpect(jsonPath("$.data.role").value("VENDOR"))
                .andExpect(jsonPath("$.error").doesNotExist());
    }

    @Test
    void failedLoginIs401InTheErrorEnvelopeWithoutInternals() throws Exception {
        when(authService.login(any()))
                .thenThrow(new BusinessException(401, "Invalid username or password"));

        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"raj@example.com\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.message").value("Invalid username or password"))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void blankCredentialsFailValidationWith400() throws Exception {
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    void registrationValidatesEmailMobileAndPasswordLength() throws Exception {
        mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Raj\",\"email\":\"not-an-email\","
                                + "\"mobile\":\"12\",\"password\":\"short\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void registrationReturnsOtpPendingWithoutTokens() throws Exception {
        when(authService.register(any())).thenReturn(
                new AuthTokenResponse(null, null, 42L, UserRole.VENDOR, true));

        mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Raj Kumar\",\"email\":\"raj@example.com\","
                                + "\"mobile\":\"9876543210\",\"password\":\"SecurePass123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.otpSent").value(true))
                .andExpect(jsonPath("$.data.accessToken").doesNotExist());
    }
}
