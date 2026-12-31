package com.farmkart.buyer.service;

import com.farmkart.buyer.client.dto.BuyerOnboardRequest;
import com.farmkart.buyer.client.dto.BuyerResponse;

/** Service contract; the implementation logic lives in BuyerServiceImpl. */
public interface BuyerService {

    BuyerResponse onboard(BuyerOnboardRequest req);

    BuyerResponse getByUserId(Long userId);

    BuyerResponse getById(Long buyerId);
}
