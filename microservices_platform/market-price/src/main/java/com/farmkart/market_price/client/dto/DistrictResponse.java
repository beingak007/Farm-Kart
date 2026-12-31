package com.farmkart.market_price.client.dto;

public record DistrictResponse(
        Long id,
        Long stateId,
        String districtName,
        String districtCode
) {}
