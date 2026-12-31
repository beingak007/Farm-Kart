package com.farmkart.rest.controller;

import com.farmkart.starter.common.dto.ApiResponse;
import com.farmkart.client.dto.seller.SellerOnboardRequest;
import com.farmkart.client.dto.seller.SellerResponse;
import com.farmkart.service.seller.SellerService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/sellers")
@Tag(name = "Seller")
public class SellerController {

    private final SellerService sellerService;

    public SellerController(SellerService sellerService) {
        this.sellerService = sellerService;
    }

    @PostMapping
    public ApiResponse<SellerResponse> onboard(@Valid @RequestBody SellerOnboardRequest request) {
        return ApiResponse.ok("Seller onboarding submitted for approval", sellerService.onboard(request));
    }

    @GetMapping("/{id}")
    public ApiResponse<SellerResponse> getById(@PathVariable Long id) {
        return ApiResponse.ok(sellerService.getById(id));
    }
}
