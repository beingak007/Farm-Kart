package com.farmkart.market_price.client.dto;

import java.time.Instant;
import java.time.LocalDate;

/** Data freshness: when the last successful sync finished and the newest arrival date stored. */
public record MandiLastSyncResponse(
        Instant lastSuccessfulSyncAt,
        LocalDate latestArrivalDate,
        String source
) {}
