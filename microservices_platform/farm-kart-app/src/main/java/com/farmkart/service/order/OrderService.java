package com.farmkart.service.order;

import com.farmkart.client.dto.order.CreateOrderRequest;
import com.farmkart.client.dto.order.OrderResponse;

/** Service contract; the implementation logic lives in OrderServiceImpl. */
public interface OrderService {

    OrderResponse createOrder(CreateOrderRequest request);

    OrderResponse getById(Long id);

    OrderResponse cancel(Long id);
}
