package com.farmkart.client.dto.seller;

import com.farmkart.client.enums.SellerStatus;

import java.time.Instant;

public record SellerResponse(
        Long id,
        Long userId,
        String farmName,
        String address,
        String state,
        String district,
        String pincode,
        SellerStatus status,
        Instant createdAt
) {
}
