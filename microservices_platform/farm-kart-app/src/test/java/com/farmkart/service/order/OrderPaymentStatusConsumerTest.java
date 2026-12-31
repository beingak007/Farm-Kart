package com.farmkart.service.order;

import com.farmkart.client.enums.OrderPaymentStatus;
import com.farmkart.client.enums.OrderStatus;
import com.farmkart.contracts.events.FkBaseEvent;
import com.farmkart.contracts.events.FkTopics;
import com.farmkart.contracts.events.PaymentFailedEvent;
import com.farmkart.contracts.events.PaymentSuccessEvent;
import com.farmkart.trade.repository.OrderRepository;
import com.farmkart.trade.repository.entity.Order;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Saga step 1 (ADR-0006): payment outcome events advance the order, with
 * idempotency by monotonic state — a replayed or late event must never
 * downgrade a settled payment.
 */
class OrderPaymentStatusConsumerTest {

    private OrderRepository orderRepository;
    private OrderPaymentStatusConsumer consumer;

    @BeforeEach
    void setUp() {
        orderRepository = mock(OrderRepository.class);
        consumer = new OrderPaymentStatusConsumer(orderRepository);
    }

    @Test
    void successfulPaymentConfirmsAPlacedOrder() {
        Order order = order(OrderStatus.PLACED, OrderPaymentStatus.PENDING);
        when(orderRepository.findById(42L)).thenReturn(Optional.of(order));

        consumer.onPaymentSuccess(paymentSuccess(42L));

        assertThat(order.getPaymentStatus()).isEqualTo(OrderPaymentStatus.PAID);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        verify(orderRepository).save(order);
    }

    @Test
    void successfulPaymentDoesNotRewindAnOrderPastPlaced() {
        Order order = order(OrderStatus.SHIPPED, OrderPaymentStatus.PENDING);
        when(orderRepository.findById(42L)).thenReturn(Optional.of(order));

        consumer.onPaymentSuccess(paymentSuccess(42L));

        assertThat(order.getPaymentStatus()).isEqualTo(OrderPaymentStatus.PAID);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.SHIPPED);
    }

    @Test
    void lateFailedEventNeverDowngradesAPaidOrder() {
        Order order = order(OrderStatus.CONFIRMED, OrderPaymentStatus.PAID);
        when(orderRepository.findById(42L)).thenReturn(Optional.of(order));

        consumer.onPaymentFailed(paymentFailed(42L));

        assertThat(order.getPaymentStatus()).isEqualTo(OrderPaymentStatus.PAID);
        verify(orderRepository, never()).save(any());
    }

    @Test
    void refundedOrdersAreNeverTouched() {
        Order order = order(OrderStatus.RETURNED, OrderPaymentStatus.REFUNDED);
        when(orderRepository.findById(42L)).thenReturn(Optional.of(order));

        consumer.onPaymentSuccess(paymentSuccess(42L));

        assertThat(order.getPaymentStatus()).isEqualTo(OrderPaymentStatus.REFUNDED);
        verify(orderRepository, never()).save(any());
    }

    @Test
    void replayedSuccessIsHarmless() {
        Order order = order(OrderStatus.CONFIRMED, OrderPaymentStatus.PAID);
        when(orderRepository.findById(42L)).thenReturn(Optional.of(order));

        consumer.onPaymentSuccess(paymentSuccess(42L));

        assertThat(order.getPaymentStatus()).isEqualTo(OrderPaymentStatus.PAID);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
    }

    @Test
    void unknownOrderAndMissingOrderIdAreIgnored() {
        when(orderRepository.findById(99L)).thenReturn(Optional.empty());

        consumer.onPaymentSuccess(paymentSuccess(99L));
        consumer.onPaymentSuccess(paymentSuccess(null));

        verify(orderRepository, never()).save(any());
    }

    private static Order order(OrderStatus status, OrderPaymentStatus paymentStatus) {
        Order order = new Order();
        order.setStatus(status);
        order.setPaymentStatus(paymentStatus);
        return order;
    }

    private static PaymentSuccessEvent paymentSuccess(Long orderId) {
        return new PaymentSuccessEvent(
                new FkBaseEvent(FkTopics.PAYMENT_SUCCESS, "test"),
                1L, orderId, 7L, null, null, null, null);
    }

    private static PaymentFailedEvent paymentFailed(Long orderId) {
        return new PaymentFailedEvent(
                new FkBaseEvent(FkTopics.PAYMENT_FAILED, "test"),
                1L, orderId, null, null, "declined", null);
    }
}
