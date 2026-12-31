package com.farmkart.farmer.service;

import com.farmkart.farmer.client.dto.FarmUpdateRequest;
import com.farmkart.farmer.client.dto.FarmerOnboardRequest;
import com.farmkart.farmer.client.dto.FarmerResponse;
import com.farmkart.farmer.client.enums.FarmerStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Service contract; the implementation logic lives in FarmerServiceImpl. */
public interface FarmerService {

    FarmerResponse onboard(FarmerOnboardRequest req);

    FarmerResponse getByUserId(Long userId);

    FarmerResponse getById(Long farmerId);

    Page<FarmerResponse> listByState(String state, Pageable pageable);

    Page<FarmerResponse> listByStatus(FarmerStatus status, Pageable pageable);

    Page<FarmerResponse> listAll(Pageable pageable);

    FarmerResponse updateFarm(Long farmerId, FarmUpdateRequest req);

    FarmerResponse verify(Long farmerId);

    FarmerResponse suspend(Long farmerId);
}
