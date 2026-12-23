package com.farmkart.market_price.client.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * A yard publishing (or re-publishing) its buying price for a material, e.g.
 * yard "Lasalgaon APMC", material "Onion", 22.50 per kg.
 */
public record YardPricePublishRequest(
        @NotBlank @Size(max = 255) String yardName,
        @NotBlank @Size(max = 255) String materialName,
        @NotBlank @Size(max = 30) String unit,
        @NotNull @Positive BigDecimal pricePerUnit,
        @Size(max = 500) String note
) {}
