package com.farmkart.security.client.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Enterprise SSO login request (SAML / OIDC) — stub, not yet live")
public record SsoLoginRequest(
        @Schema(description = "SSO provider key", example = "SAML", allowableValues = {"SAML", "OIDC"})
        @NotBlank String provider,
        @Schema(description = "Base64 SAMLResponse from the identity provider (SAML flow)")
        String samlResponse,
        @Schema(description = "Authorization code from the identity provider (OIDC flow)")
        String authorizationCode,
        @Schema(description = "Redirect URI the code was issued for (OIDC flow)")
        String redirectUri
) {
}
