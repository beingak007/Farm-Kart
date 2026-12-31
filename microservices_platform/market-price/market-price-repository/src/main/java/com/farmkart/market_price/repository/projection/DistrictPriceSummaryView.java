package com.farmkart.market_price.repository.projection;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Aggregated district-level view of one commodity's prices on one arrival date. */
public interface DistrictPriceSummaryView {

    Long getDistrictId();

    String getDistrictName();

    String getStateName();

    LocalDate getArrivalDate();

    Long getMarketCount();

    BigDecimal getMinPrice();

    BigDecimal getMaxPrice();

    Double getAvgModalPrice();
}
