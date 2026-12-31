package com.farmkart.market_price.rest.controller;

import com.farmkart.common.rest.security.FkSecurityContext;
import com.farmkart.market_price.client.dto.YardPricePublishRequest;
import com.farmkart.market_price.client.dto.YardPriceResponse;
import com.farmkart.market_price.service.YardPriceService;
import com.farmkart.starter.common.dto.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The yard price board (FARM-029): yards publish what they pay per material;
 * farmers (and guests — the board is public read, like mandi rates) browse it
 * before sending a yard request.
 */
@RestController
@RequestMapping("/api/v1/market-prices/yard")
@Tag(name = "Yard Prices", description = "Buying prices published by yards; browsable by farmers without login")
public class YardPriceController {

    private final YardPriceService yardPriceService;

    public YardPriceController(YardPriceService yardPriceService) {
        this.yardPriceService = yardPriceService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('YARD_OWNER', 'DISTRIBUTOR', 'MASTER_ADMIN')")
    @Operation(summary = "Publish the yard's buying price for a material",
            description = "Republishing the same yard+material replaces the active price (history is kept).")
    public ApiResponse<YardPriceResponse> publish(@Valid @RequestBody YardPricePublishRequest request) {
        return ApiResponse.ok("Price published to the board.",
                yardPriceService.publish(FkSecurityContext.currentUserId(), request));
    }

    @GetMapping
    @Operation(summary = "Browse the active price board",
            description = "Filter by material (best price first) or by yard. No login needed.")
    public ApiResponse<Page<YardPriceResponse>> board(
            @RequestParam(required = false) String material,
            @RequestParam(required = false) String yard,
            Pageable pageable) {
        return ApiResponse.ok(yardPriceService.board(material, yard, pageable));
    }
}
