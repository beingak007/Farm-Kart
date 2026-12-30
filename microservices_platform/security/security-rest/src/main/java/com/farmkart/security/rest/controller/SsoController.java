package com.farmkart.security.rest.controller;

import com.farmkart.security.client.dto.AuthTokenResponse;
import com.farmkart.security.client.dto.SsoLoginRequest;
import com.farmkart.security.client.dto.SsoProviderResponse;
import com.farmkart.security.service.sso.SsoService;
import com.farmkart.starter.common.dto.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Enterprise SSO (SAML / OIDC) — STUB endpoints. The API surface is fixed so
 * the frontend and gateway wiring stay stable; login returns 501 until a real
 * identity-provider integration lands in {@code SsoService}.
 */
@RestController
@RequestMapping("/api/v1/auth/sso")
@Tag(name = "SSO", description = "Single sign-on: provider directory (live) and enterprise SAML/OIDC login (stub)")
@SecurityRequirements
public class SsoController {

    private final SsoService ssoService;

    public SsoController(SsoService ssoService) {
        this.ssoService = ssoService;
    }

    @GetMapping("/providers")
    @Operation(summary = "List sign-in providers",
            description = "Every provider the platform offers: Google/Microsoft (live, via /api/v1/auth/oauth/login) "
                    + "and enterprise SAML/OIDC (stub, disabled).")
    public ApiResponse<List<SsoProviderResponse>> providers() {
        return ApiResponse.ok(ssoService.providers());
    }

    @PostMapping("/login")
    @Operation(summary = "Enterprise SSO login (stub)",
            description = "Reserved for SAML/OIDC enterprise identity providers. Always answers 501 until the "
                    + "integration is enabled; Google and Microsoft logins use /api/v1/auth/oauth/login instead.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "501", description = "Enterprise SSO not enabled yet"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Unknown SSO provider")
    })
    public ApiResponse<AuthTokenResponse> login(@Valid @RequestBody SsoLoginRequest request) {
        return ApiResponse.ok(ssoService.login(request));
    }
}
