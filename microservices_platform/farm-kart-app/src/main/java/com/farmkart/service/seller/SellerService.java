package com.farmkart.service.seller;

import com.farmkart.client.dto.seller.SellerOnboardRequest;
import com.farmkart.client.dto.seller.SellerResponse;

/** Service contract; the implementation logic lives in SellerServiceImpl. */
public interface SellerService {

    SellerResponse onboard(SellerOnboardRequest request);

    SellerResponse getById(Long id);
}
