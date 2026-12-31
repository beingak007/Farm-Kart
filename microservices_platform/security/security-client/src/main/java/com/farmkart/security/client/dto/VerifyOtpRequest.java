package com.farmkart.security.client.dto;

import com.farmkart.client.enums.UserRole;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Verify OTP and complete mobile login")
public record VerifyOtpRequest(
        @Schema(description = "Mobile number OTP was sent to", example = "9876543210", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Pattern(regexp = "^\\+?[0-9]{10,15}$") String mobile,
        @Schema(description = "6-digit OTP received via SMS", example = "654321", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(min = 6, max = 6) String otp,
        @Schema(description = "Account type when this number is new: BUYER, FARMER, YARD_OWNER or "
                + "WAREHOUSE_OWNER (existing accounts keep their role; defaults to BUYER)",
                example = "FARMER")
        UserRole role
) {
}
