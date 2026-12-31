package com.farmkart.market_price.client.dto;

public record MandiMarketResponse(
        Long id,
        Long districtId,
        String marketName,
        String marketCode
) {}
