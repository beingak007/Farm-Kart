package com.farmkart.market_price.rest.controller;

import com.farmkart.market_price.client.dto.DistrictPriceSummaryResponse;
import com.farmkart.market_price.client.dto.MandiLastSyncResponse;
import com.farmkart.market_price.client.dto.MandiPriceResponse;
import com.farmkart.market_price.client.dto.PageResponse;
import com.farmkart.market_price.service.MandiPriceQueryService;
import com.farmkart.starter.common.dto.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * District-wise mandi price APIs over the ingested AGMARKNET data. Prices are
 * INR per quintal as reported by the government source; these are public reads
 * (guest browsing), writes happen only through ingestion.
 */
@RestController
@RequestMapping("/api/v1/mandi-prices")
@Tag(name = "Mandi Prices", description = "Daily and historical mandi prices across India")
public class MandiPriceController {

    private final MandiPriceQueryService queryService;

    public MandiPriceController(MandiPriceQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping
    @Operation(summary = "Browse prices with optional state/district/commodity/date filters, paged")
    public ApiResponse<PageResponse<MandiPriceResponse>> search(
            @RequestParam(required = false) String state,
            @RequestParam(required = false) String district,
            @RequestParam(required = false) String commodity,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(queryService.search(state, district, commodity, date, page, size));
    }

    @GetMapping("/district-wise")
    @Operation(summary = "One commodity aggregated per district on a date (default: latest reported)")
    public ApiResponse<List<DistrictPriceSummaryResponse>> districtWise(
            @RequestParam String commodity,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResponse.ok(queryService.districtWise(commodity, date));
    }

    @GetMapping("/market-wise")
    @Operation(summary = "Latest price per market of one commodity inside one district")
    public ApiResponse<List<MandiPriceResponse>> marketWise(
            @RequestParam String district,
            @RequestParam(required = false) String state,
            @RequestParam String commodity) {
        return ApiResponse.ok(queryService.marketWise(district, state, commodity));
    }

    @GetMapping("/history")
    @Operation(summary = "Historical prices of one commodity in one district between two dates")
    public ApiResponse<List<MandiPriceResponse>> history(
            @RequestParam String district,
            @RequestParam(required = false) String state,
            @RequestParam String commodity,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.ok(queryService.history(district, state, commodity, from, to));
    }

    @GetMapping("/compare")
    @Operation(summary = "Compare one commodity across districts, each on its latest reported date")
    public ApiResponse<List<DistrictPriceSummaryResponse>> compare(
            @RequestParam String commodity,
            @RequestParam List<Long> districts) {
        return ApiResponse.ok(queryService.compare(commodity, districts));
    }

    @GetMapping("/last-sync")
    @Operation(summary = "Data freshness: last successful sync and newest arrival date held")
    public ApiResponse<MandiLastSyncResponse> lastSync() {
        return ApiResponse.ok(queryService.lastSync());
    }
}
