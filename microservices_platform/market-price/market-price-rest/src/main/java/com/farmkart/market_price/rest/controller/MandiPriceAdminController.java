package com.farmkart.market_price.rest.controller;

import com.farmkart.market_price.client.dto.MandiSyncRunResponse;
import com.farmkart.market_price.service.MandiPriceQueryService;
import com.farmkart.market_price.service.ingestion.MandiPriceIngestionService;
import com.farmkart.starter.common.dto.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Admin-only ingestion controls (the /api/v1/admin/ prefix is MASTER_ADMIN in
 * {@code FkApiRoleRegistry}): trigger a manual sync, inspect recent runs.
 */
@RestController
@RequestMapping("/api/v1/admin")
@Tag(name = "Mandi Price Admin", description = "Manual sync and ingestion run log")
public class MandiPriceAdminController {

    private final MandiPriceIngestionService ingestionService;
    private final MandiPriceQueryService queryService;

    public MandiPriceAdminController(MandiPriceIngestionService ingestionService,
                                     MandiPriceQueryService queryService) {
        this.ingestionService = ingestionService;
        this.queryService = queryService;
    }

    @PostMapping("/sync-mandi-prices")
    @Operation(summary = "Run a mandi price sync now (blocks until the run finishes)")
    public ApiResponse<MandiSyncRunResponse> syncNow() {
        return ApiResponse.ok(ingestionService.syncManually());
    }

    @GetMapping("/sync-mandi-prices/runs")
    @Operation(summary = "Last 20 ingestion runs, newest first")
    public ApiResponse<List<MandiSyncRunResponse>> recentRuns() {
        return ApiResponse.ok(queryService.listRecentRuns());
    }
}
