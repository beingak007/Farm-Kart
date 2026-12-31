package com.farmkart.security.client.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "A single sign-on provider offered by the platform")
public record SsoProviderResponse(
        @Schema(description = "Provider key", example = "GOOGLE")
        String provider,
        @Schema(description = "Human-readable name shown on the login screen", example = "Google")
        String displayName,
        @Schema(description = "Whether this provider is live; stubbed providers report false")
        boolean enabled,
        @Schema(description = "Endpoint the frontend calls to log in with this provider",
                example = "/api/v1/auth/oauth/login")
        String loginEndpoint
) {
}
