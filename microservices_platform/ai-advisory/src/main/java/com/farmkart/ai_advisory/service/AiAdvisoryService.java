package com.farmkart.ai_advisory.service;

import com.farmkart.ai_advisory.client.dto.CropRecommendationRequest;
import com.farmkart.ai_advisory.client.dto.CropRecommendationResponse;
import com.farmkart.ai_advisory.client.dto.DemandForecastRequest;
import com.farmkart.ai_advisory.client.dto.DemandForecastResponse;
import com.farmkart.ai_advisory.repository.entity.AdvisoryLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Service contract; the implementation logic lives in AiAdvisoryServiceImpl. */
public interface AiAdvisoryService {

    CropRecommendationResponse recommendCrops(CropRecommendationRequest req);

    DemandForecastResponse forecastDemand(DemandForecastRequest req);

    Page<AdvisoryLog> getHistory(Long farmerId, Pageable pageable);
}
