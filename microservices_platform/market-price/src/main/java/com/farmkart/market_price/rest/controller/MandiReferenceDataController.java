package com.farmkart.market_price.rest.controller;

import com.farmkart.market_price.client.dto.CommodityResponse;
import com.farmkart.market_price.client.dto.DistrictResponse;
import com.farmkart.market_price.client.dto.MandiMarketResponse;
import com.farmkart.market_price.client.dto.StateResponse;
import com.farmkart.market_price.service.MandiPriceQueryService;
import com.farmkart.starter.common.dto.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Reference data of the mandi price platform: states, districts, APMC/mandi
 * markets and commodities, grown from the AGMARKNET feed itself. Public reads
 * — the guest dashboard builds its cascading filters from these.
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Mandi Reference Data", description = "States, districts, mandi markets and commodities")
public class MandiReferenceDataController {

    private final MandiPriceQueryService queryService;

    public MandiReferenceDataController(MandiPriceQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping("/states")
    public ApiResponse<List<StateResponse>> states() {
        return ApiResponse.ok(queryService.listStates());
    }

    @GetMapping("/districts")
    public ApiResponse<List<DistrictResponse>> districts(@RequestParam Long stateId) {
        return ApiResponse.ok(queryService.listDistricts(stateId));
    }

    @GetMapping("/markets")
    public ApiResponse<List<MandiMarketResponse>> markets(@RequestParam Long districtId) {
        return ApiResponse.ok(queryService.listMarkets(districtId));
    }

    @GetMapping("/commodities")
    public ApiResponse<List<CommodityResponse>> commodities() {
        return ApiResponse.ok(queryService.listCommodities());
    }
}
