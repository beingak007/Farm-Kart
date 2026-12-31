package com.farmkart.farmer.client.dto;

import com.farmkart.farmer.client.enums.YardRequestStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record YardRequestResponse(
        Long id,
        Long farmerId,
        String materialName,
        BigDecimal quantity,
        String unit,
        BigDecimal expectedPrice,
        String yardName,
        String note,
        YardRequestStatus status,
        String decisionNote,
        Instant requestedAt,
        Instant decidedAt,
        Instant completedAt
) {}
