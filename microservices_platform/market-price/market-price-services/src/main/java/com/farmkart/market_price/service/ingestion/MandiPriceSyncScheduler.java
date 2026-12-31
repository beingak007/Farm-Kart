package com.farmkart.market_price.service.ingestion;

import com.farmkart.market_price.repository.entity.MandiIngestionRun;
import com.farmkart.market_price.service.config.MandiIngestionProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Daily scheduled sync of the AGMARKNET feed. AGMARKNET publishes during the
 * morning, so the default cron (07:30 IST) catches the fresh day; both cron
 * and zone are configurable. The run is skipped — not failed — when ingestion
 * is disabled or no API key is configured.
 */
@Component
public class MandiPriceSyncScheduler {

    private static final Logger log = LoggerFactory.getLogger(MandiPriceSyncScheduler.class);

    private final MandiPriceIngestionService ingestionService;
    private final MandiIngestionProperties props;

    public MandiPriceSyncScheduler(MandiPriceIngestionService ingestionService,
                                   MandiIngestionProperties props) {
        this.ingestionService = ingestionService;
        this.props = props;
    }

    @Scheduled(cron = "${farmkart.mandi.ingestion.cron:0 30 7 * * *}",
            zone = "${farmkart.mandi.ingestion.zone:Asia/Kolkata}")
    public void dailySync() {
        if (!props.enabled()) {
            log.debug("Mandi price sync disabled (farmkart.mandi.ingestion.enabled=false)");
            return;
        }
        if (!props.hasApiKey()) {
            log.warn("Mandi price sync skipped: DATA_GOV_IN_API_KEY is not set "
                    + "(free key from https://data.gov.in)");
            return;
        }
        try {
            ingestionService.syncNow(MandiIngestionRun.TriggerType.SCHEDULED);
        } catch (Exception e) {
            // Already logged and recorded in mandi_ingestion_runs; never let the
            // scheduler thread die on a bad day.
            log.error("Scheduled mandi price sync failed", e);
        }
    }
}
