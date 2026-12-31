package com.farmkart.market_price.service.ingestion;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/** One page of the data.gov.in resource API: paging envelope plus records. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record DataGovMandiPage(
        Integer total,
        Integer count,
        List<DataGovMandiRecord> records
) {}
