package com.farmkart.market_price.service.ingestion;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * One raw record of data.gov.in resource {@code 9ef84268-d588-465a-a308-a864a43d0070}
 * ("Current Daily Price of Various Commodities from Various Markets (Mandi)").
 * Field names verified against the live API. Prices are mapped as strings and
 * parsed defensively: the source serves numbers, but blank/placeholder values
 * must never silently become zero.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record DataGovMandiRecord(
        String state,
        String district,
        String market,
        String commodity,
        String variety,
        String grade,
        @JsonProperty("arrival_date") String arrivalDate,
        @JsonProperty("min_price") String minPrice,
        @JsonProperty("max_price") String maxPrice,
        @JsonProperty("modal_price") String modalPrice
) {}
