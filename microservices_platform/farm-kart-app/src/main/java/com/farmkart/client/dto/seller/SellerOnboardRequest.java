package com.farmkart.client.dto.seller;

import com.farmkart.client.enums.SellerStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record SellerOnboardRequest(
        @NotNull Long userId,
        @NotBlank String farmName,
        String address,
        String state,
        String district,
        String pincode,
        String bankAccount,
        String ifsc,
        String kycDocumentUrl
) {
}
