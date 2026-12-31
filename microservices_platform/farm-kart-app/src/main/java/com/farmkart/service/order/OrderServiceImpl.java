package com.farmkart.service.order;

import com.farmkart.starter.common.aop.FkAudit;
import com.farmkart.client.dto.order.CreateOrderRequest;
import com.farmkart.client.dto.order.OrderResponse;
import com.farmkart.client.enums.OrderStatus;
import com.farmkart.trade.repository.OrderRepository;
import com.farmkart.trade.repository.entity.Order;
import com.farmkart.trade.repository.entity.OrderItem;
import com.farmkart.client.constants.FarmKartServiceConstants;
import com.farmkart.client.enums.OrderCancelReasonEnum;
import com.farmkart.starter.common.constants.FkCurrencyConstants;
import com.farmkart.starter.common.enums.FkCurrencyEnum;
import com.farmkart.starter.common.events.DomainEventPublisher;
import com.farmkart.contracts.events.FkBaseEvent;
import com.farmkart.contracts.events.FkTopics;
import com.farmkart.contracts.events.OrderCancelledEvent;
import com.farmkart.contracts.events.OrderCreatedEvent;
import com.farmkart.starter.common.exception.BusinessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;

@Service
public class OrderServiceImpl implements OrderService {

    private final OrderRepository orderRepository;
    private final DomainEventPublisher eventPublisher;

    public OrderServiceImpl(OrderRepository orderRepository, DomainEventPublisher eventPublisher) {
        this.orderRepository = orderRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional("appPostgresTransactionManager")
    @FkAudit(action = "ORDER_PLACE")
    public OrderResponse createOrder(CreateOrderRequest request) {
        Order order = new Order();
        order.setBuyerId(request.buyerId());
        order.setSellerId(request.sellerId());
        order.setShippingAddress(request.shippingAddress());

        BigDecimal total = BigDecimal.ZERO;
        for (CreateOrderRequest.CartItemRequest item : request.cartItems()) {
            OrderItem orderItem = new OrderItem();
            orderItem.setOrder(order);
            orderItem.setProductId(item.productId());
            orderItem.setQuantity(item.quantity());
            orderItem.setUnitPrice(item.unitPrice());
            BigDecimal subtotal = item.unitPrice().multiply(item.quantity());
            orderItem.setSubtotal(subtotal);
            order.getItems().add(orderItem);
            total = total.add(subtotal);
        }
        order.setTotalAmount(total);
        orderRepository.save(order);

        FkCurrencyEnum currency = resolveCurrency(request.currency());

        OrderCreatedEvent event = new OrderCreatedEvent(
                new FkBaseEvent(FkTopics.ORDER_CREATED, FarmKartServiceConstants.SERVICE_ORIGIN),
                order.getId(), order.getBuyerId(), order.getSellerId(),
                order.getTotalAmount(), currency.getValue(), Instant.now());
        eventPublisher.publish(FkTopics.ORDER_CREATED, String.valueOf(order.getId()), event);

        return toResponse(order);
    }

    @Transactional(value = "appPostgresTransactionManager", readOnly = true)
    public OrderResponse getById(Long id) {
        Order order = orderRepository.findById(id)
                .orElseThrow(() -> new BusinessException(404, "Order not found"));
        return toResponse(order);
    }

    @Transactional("appPostgresTransactionManager")
    @FkAudit(action = "ORDER_CANCEL")
    public OrderResponse cancel(Long id) {
        Order order = orderRepository.findById(id)
                .orElseThrow(() -> new BusinessException(404, "Order not found"));

        if (order.getStatus() == OrderStatus.DELIVERED || order.getStatus() == OrderStatus.CANCELLED) {
            throw new BusinessException("Order cannot be cancelled");
        }
        order.setStatus(OrderStatus.CANCELLED);

        OrderCancelledEvent event = new OrderCancelledEvent(
                new FkBaseEvent(FkTopics.ORDER_CANCELLED, FarmKartServiceConstants.SERVICE_ORIGIN),
                order.getId(), order.getBuyerId(), OrderCancelReasonEnum.USER_REQUESTED.getValue(), Instant.now());
        eventPublisher.publish(FkTopics.ORDER_CANCELLED, String.valueOf(order.getId()), event);

        return toResponse(order);
    }

    private OrderResponse toResponse(Order order) {
        var items = order.getItems().stream()
                .map(i -> new OrderResponse.OrderItemResponse(
                        i.getProductId(), i.getQuantity(), i.getUnitPrice(), i.getSubtotal()))
                .toList();
        return new OrderResponse(
                order.getId(),
                order.getBuyerId(),
                order.getSellerId(),
                order.getTotalAmount(),
                order.getStatus(),
                order.getPaymentStatus(),
                order.getShippingAddress(),
                items,
                order.getCreatedAt());
    }

    private FkCurrencyEnum resolveCurrency(String currencyCode) {
        if (currencyCode == null || currencyCode.isBlank()) {
            return FkCurrencyConstants.DEFAULT;
        }
        FkCurrencyEnum currency = FkCurrencyEnum.getFkCurrencyEnum(currencyCode.toUpperCase());
        if (currency == null) {
            throw new BusinessException("Unsupported currency: " + currencyCode);
        }
        return currency;
    }
}
