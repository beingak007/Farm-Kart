package com.farmkart.farmer.client.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Farmer's offer to deliver produce to a yard at an expected price, e.g.
 * 750.5 kg of onion at 22.50/kg to "Lasalgaon APMC Yard".
 */
public record YardRequestCreateRequest(
        @NotBlank @Size(max = 255) String materialName,
        @NotNull @Positive BigDecimal quantity,
        @NotBlank @Size(max = 30) String unit,
        @NotNull @Positive BigDecimal expectedPrice,
        @NotBlank @Size(max = 255) String yardName,
        @Size(max = 500) String note
) {}
