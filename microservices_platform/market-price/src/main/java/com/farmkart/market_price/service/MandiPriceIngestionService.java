package com.farmkart.market_price.service;

import com.farmkart.market_price.client.dto.MandiSyncRunResponse;
import com.farmkart.market_price.repository.entity.MandiIngestionRun;

/** Service contract; the implementation logic lives in MandiPriceIngestionServiceImpl. */
public interface MandiPriceIngestionService {

    MandiSyncRunResponse syncManually();

    MandiSyncRunResponse syncNow(MandiIngestionRun.TriggerType trigger);
}
