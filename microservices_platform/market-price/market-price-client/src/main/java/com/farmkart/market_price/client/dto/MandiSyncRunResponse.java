package com.farmkart.market_price.client.dto;

import java.time.Instant;

/** Outcome of one ingestion run against the government open-data source. */
public record MandiSyncRunResponse(
        Long id,
        String source,
        String triggerType,
        String status,
        Instant startedAt,
        Instant finishedAt,
        int recordsFetched,
        int recordsInserted,
        int recordsUpdated,
        int recordsSkipped,
        int recordsRejected,
        String errorMessage
) {}
