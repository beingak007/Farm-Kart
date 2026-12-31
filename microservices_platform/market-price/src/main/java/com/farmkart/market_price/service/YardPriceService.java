package com.farmkart.market_price.service;

import com.farmkart.market_price.client.dto.YardPricePublishRequest;
import com.farmkart.market_price.client.dto.YardPriceResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Service contract; the implementation logic lives in YardPriceServiceImpl. */
public interface YardPriceService {

    YardPriceResponse publish(Long publisherUserId, YardPricePublishRequest request);

    Page<YardPriceResponse> board(String materialName, String yardName, Pageable pageable);
}
