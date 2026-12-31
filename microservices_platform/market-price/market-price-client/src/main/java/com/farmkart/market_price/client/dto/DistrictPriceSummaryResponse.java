package com.farmkart.market_price.client.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Aggregated prices of one commodity in one district on one arrival date. */
public record DistrictPriceSummaryResponse(
        Long districtId,
        String districtName,
        String stateName,
        LocalDate arrivalDate,
        long marketCount,
        BigDecimal minPrice,
        BigDecimal maxPrice,
        BigDecimal avgModalPrice
) {}
