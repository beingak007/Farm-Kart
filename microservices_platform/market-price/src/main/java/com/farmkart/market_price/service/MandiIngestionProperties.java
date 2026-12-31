package com.farmkart.market_price.service;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Ingestion settings for the Government of India open-data mandi price feed
 * (AGMARKNET daily prices served by api.data.gov.in).
 *
 * <p>The API key is personal and free: register at https://data.gov.in and set
 * it through the {@code DATA_GOV_IN_API_KEY} environment variable. Without a
 * key the scheduled sync stays off and the manual sync endpoint explains why.
 *
 * <p>{@code cron}/{@code zone} are read directly by the scheduler annotation;
 * they are declared in application.yml next to these properties.
 */
@ConfigurationProperties(prefix = "farmkart.mandi.ingestion")
public record MandiIngestionProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("https://api.data.gov.in") String baseUrl,
        @DefaultValue("9ef84268-d588-465a-a308-a864a43d0070") String resourceId,
        @DefaultValue("") String apiKey,
        @DefaultValue("500") int pageSize,
        @DefaultValue("40") int maxPages,
        @DefaultValue("3") int correctionWindowDays,
        @DefaultValue("AGMARKNET via data.gov.in") String sourceName,
        @DefaultValue("5000") int connectTimeoutMs,
        @DefaultValue("30000") int readTimeoutMs,
        @DefaultValue("3") int retryMaxAttempts,
        @DefaultValue("2000") long retryBackoffMs
) {
    public boolean hasApiKey() {
        return apiKey != null && !apiKey.isBlank();
    }
}

/** Registers the properties record above for the market-price module. */
@org.springframework.context.annotation.Configuration
@org.springframework.boot.context.properties.EnableConfigurationProperties(MandiIngestionProperties.class)
class MandiIngestionConfig {
}
