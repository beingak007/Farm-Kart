package com.farmkart.farmer.rest.controller;

import com.farmkart.common.rest.security.FkSecurityContext;
import com.farmkart.farmer.client.dto.YardRequestCreateRequest;
import com.farmkart.farmer.client.dto.YardRequestDecisionRequest;
import com.farmkart.farmer.client.dto.YardRequestResponse;
import com.farmkart.farmer.client.enums.YardRequestStatus;
import com.farmkart.farmer.service.YardRequestService;
import com.farmkart.starter.common.dto.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Farmer → yard delivery requests (FARM-028). Farmer side (SELLER/VENDOR)
 * creates, cancels and completes; yard side (DISTRIBUTOR) works the pending
 * inbox and accepts/rejects. The farmer delivers only after acceptance.
 */
@RestController
@RequestMapping("/api/v1/yard-requests")
@Tag(name = "Yard Requests", description = "Farmer offers produce to a yard; the yard accepts before delivery")
public class YardRequestController {

    private final YardRequestService yardRequestService;

    public YardRequestController(YardRequestService yardRequestService) {
        this.yardRequestService = yardRequestService;
    }

    // ── Farmer side ─────────────────────────────────────────────────────────

    @PostMapping
    @PreAuthorize("hasAnyRole('FARMER', 'SELLER', 'VENDOR', 'MASTER_ADMIN')")
    @Operation(summary = "Offer material to a yard",
            description = "Creates a PENDING request: material, quantity, expected price, target yard.")
    public ApiResponse<YardRequestResponse> create(@Valid @RequestBody YardRequestCreateRequest request) {
        return ApiResponse.ok("Request sent to the yard. Deliver only after it is accepted.",
                yardRequestService.create(FkSecurityContext.currentUserId(), request));
    }

    @GetMapping("/mine")
    @PreAuthorize("hasAnyRole('FARMER', 'SELLER', 'VENDOR', 'MASTER_ADMIN')")
    @Operation(summary = "List the caller's yard requests, newest first")
    public ApiResponse<Page<YardRequestResponse>> mine(Pageable pageable) {
        return ApiResponse.ok(yardRequestService.myRequests(FkSecurityContext.currentUserId(), pageable));
    }

    @PatchMapping("/{requestId}/cancel")
    @PreAuthorize("hasAnyRole('FARMER', 'SELLER', 'VENDOR', 'MASTER_ADMIN')")
    @Operation(summary = "Withdraw a pending request")
    public ApiResponse<YardRequestResponse> cancel(@PathVariable Long requestId) {
        return ApiResponse.ok(yardRequestService.cancel(requestId, FkSecurityContext.currentUserId()));
    }

    @PatchMapping("/{requestId}/complete")
    @PreAuthorize("hasAnyRole('FARMER', 'SELLER', 'VENDOR', 'MASTER_ADMIN')")
    @Operation(summary = "Mark material delivered to the yard",
            description = "Allowed only once the yard has ACCEPTED the request.")
    public ApiResponse<YardRequestResponse> complete(@PathVariable Long requestId) {
        return ApiResponse.ok(yardRequestService.complete(requestId, FkSecurityContext.currentUserId()));
    }

    // ── Yard side ───────────────────────────────────────────────────────────

    @GetMapping("/pending")
    @PreAuthorize("hasAnyRole('YARD_OWNER', 'DISTRIBUTOR', 'MASTER_ADMIN')")
    @Operation(summary = "Yard inbox: pending offers, oldest first")
    public ApiResponse<Page<YardRequestResponse>> pending(Pageable pageable) {
        return ApiResponse.ok(yardRequestService.pending(pageable));
    }

    @GetMapping("/all")
    @PreAuthorize("hasAnyRole('YARD_OWNER', 'DISTRIBUTOR', 'MASTER_ADMIN')")
    @Operation(summary = "Everything farmers have published",
            description = "Newest first; optional ?status= filter (PENDING, ACCEPTED, REJECTED, CANCELLED, COMPLETED).")
    public ApiResponse<Page<YardRequestResponse>> all(
            @RequestParam(required = false) YardRequestStatus status, Pageable pageable) {
        return ApiResponse.ok(yardRequestService.browse(status, pageable));
    }

    @PatchMapping("/{requestId}/accept")
    @PreAuthorize("hasAnyRole('YARD_OWNER', 'DISTRIBUTOR', 'MASTER_ADMIN')")
    @Operation(summary = "Accept the offer — the farmer may now bring the material")
    public ApiResponse<YardRequestResponse> accept(@PathVariable Long requestId,
                                                   @Valid @RequestBody(required = false) YardRequestDecisionRequest decision) {
        return ApiResponse.ok(yardRequestService.accept(requestId, decision != null ? decision.note() : null));
    }

    @PatchMapping("/{requestId}/reject")
    @PreAuthorize("hasAnyRole('YARD_OWNER', 'DISTRIBUTOR', 'MASTER_ADMIN')")
    @Operation(summary = "Reject the offer")
    public ApiResponse<YardRequestResponse> reject(@PathVariable Long requestId,
                                                   @Valid @RequestBody(required = false) YardRequestDecisionRequest decision) {
        return ApiResponse.ok(yardRequestService.reject(requestId, decision != null ? decision.note() : null));
    }
}
