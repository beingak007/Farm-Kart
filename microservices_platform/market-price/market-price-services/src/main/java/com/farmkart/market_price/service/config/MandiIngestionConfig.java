package com.farmkart.market_price.service.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Registers the mandi ingestion properties for the market-price module. */
@Configuration
@EnableConfigurationProperties(MandiIngestionProperties.class)
public class MandiIngestionConfig {
}
