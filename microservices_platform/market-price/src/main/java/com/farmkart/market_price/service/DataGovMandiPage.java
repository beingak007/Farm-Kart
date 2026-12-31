package com.farmkart.market_price.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/** One page of the data.gov.in resource API: paging envelope plus records. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record DataGovMandiPage(
        Integer total,
        Integer count,
        List<DataGovMandiRecord> records
) {}

/**
 * One raw record of data.gov.in resource {@code 9ef84268-d588-465a-a308-a864a43d0070}
 * ("Current Daily Price of Various Commodities from Various Markets (Mandi)").
 * Field names verified against the live API. Prices are mapped as strings and
 * parsed defensively: the source serves numbers, but blank/placeholder values
 * must never silently become zero.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
record DataGovMandiRecord(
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
