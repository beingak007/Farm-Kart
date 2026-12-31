package com.farmkart.market_price.client.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record YardPriceResponse(
        Long id,
        String yardName,
        String materialName,
        String unit,
        BigDecimal pricePerUnit,
        String note,
        boolean active,
        Instant publishedAt
) {}
