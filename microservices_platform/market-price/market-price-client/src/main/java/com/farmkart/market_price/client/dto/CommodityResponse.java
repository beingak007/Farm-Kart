package com.farmkart.market_price.client.dto;

public record CommodityResponse(
        Long id,
        String commodityName,
        String commodityCategory
) {}
