package com.farmkart.security.client.dto;

import com.farmkart.client.enums.UserRole;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Google or Microsoft OAuth login request")
public record OAuthLoginRequest(
        @Schema(description = "OAuth provider", example = "GOOGLE", allowableValues = {"GOOGLE", "MICROSOFT"})
        @NotBlank String provider,
        @Schema(description = "Google ID token (required for GOOGLE provider)")
        String idToken,
        @Schema(description = "Microsoft access token (required for MICROSOFT provider)")
        String accessToken,
        @Schema(description = "Account type when this login creates the account: BUYER, FARMER, "
                + "YARD_OWNER or WAREHOUSE_OWNER (existing accounts keep their role; defaults to BUYER)",
                example = "FARMER")
        UserRole role) {}
