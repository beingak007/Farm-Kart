package com.farmkart.market_price.client.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * One daily mandi price report. Prices are INR per quintal exactly as the
 * government source reported them; min/max may be null when the source did
 * not report them (never zero-filled).
 */
public record MandiPriceResponse(
        Long id,
        String state,
        String district,
        String market,
        String commodity,
        String variety,
        String grade,
        LocalDate arrivalDate,
        BigDecimal minPrice,
        BigDecimal maxPrice,
        BigDecimal modalPrice,
        String priceUnit,
        String source,
        Instant updatedAt
) {
    public static final String UNIT_INR_PER_QUINTAL = "INR/quintal";
}
