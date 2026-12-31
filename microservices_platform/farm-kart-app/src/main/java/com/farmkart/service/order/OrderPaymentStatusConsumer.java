package com.farmkart.service.order;

import com.farmkart.client.constants.FarmKartServiceConstants;
import com.farmkart.client.enums.OrderPaymentStatus;
import com.farmkart.client.enums.OrderStatus;
import com.farmkart.contracts.events.FkTopics;
import com.farmkart.contracts.events.PaymentFailedEvent;
import com.farmkart.contracts.events.PaymentSuccessEvent;
import com.farmkart.trade.repository.OrderRepository;
import com.farmkart.trade.repository.entity.Order;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Order side of the order↔payment saga (ADR-0006): reacts to payment outcome
 * events and advances the order's payment status. A successful payment also
 * confirms an order that is still in {@code PLACED}.
 *
 * <p>Idempotency is achieved through monotonic state transitions rather than
 * the shared {@link com.farmkart.starter.common.events.DurableEventGuard}:
 * the guard's store is keyed by event id alone, and these events are already
 * recorded there by the in-process audit consumer, so a second consumer in the
 * same deployable would be starved. Re-applying the same payment status is
 * harmless, and a terminal status is never downgraded.</p>
 */
@Component
public class OrderPaymentStatusConsumer {

    private static final Logger log = LoggerFactory.getLogger(OrderPaymentStatusConsumer.class);

    private final OrderRepository orderRepository;

    public OrderPaymentStatusConsumer(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    /** Marks the order paid and confirms it when still in PLACED. */
    @KafkaListener(topics = FkTopics.PAYMENT_SUCCESS, groupId = FarmKartServiceConstants.KAFKA_GROUP_ORDER_SAGA)
    @Transactional("appPostgresTransactionManager")
    public void onPaymentSuccess(PaymentSuccessEvent event) {
        applyPaymentStatus(event.orderId(), OrderPaymentStatus.PAID);
    }

    /** Records the failed payment attempt on the order. */
    @KafkaListener(topics = FkTopics.PAYMENT_FAILED, groupId = FarmKartServiceConstants.KAFKA_GROUP_ORDER_SAGA)
    @Transactional("appPostgresTransactionManager")
    public void onPaymentFailed(PaymentFailedEvent event) {
        applyPaymentStatus(event.orderId(), OrderPaymentStatus.FAILED);
    }

    private void applyPaymentStatus(Long orderId, OrderPaymentStatus target) {
        if (orderId == null) {
            log.warn("Payment event without orderId; ignoring (target status {})", target);
            return;
        }
        Order order = orderRepository.findById(orderId).orElse(null);
        if (order == null) {
            log.warn("Payment event for unknown order {}; ignoring (target status {})", orderId, target);
            return;
        }
        OrderPaymentStatus current = order.getPaymentStatus();
        if (current == OrderPaymentStatus.REFUNDED
                || (current == OrderPaymentStatus.PAID && target == OrderPaymentStatus.FAILED)) {
            // Never downgrade a settled payment: a late or replayed FAILED event
            // must not overwrite PAID/REFUNDED.
            log.warn("Ignoring payment status {} for order {} already in {}", target, orderId, current);
            return;
        }
        order.setPaymentStatus(target);
        if (target == OrderPaymentStatus.PAID && order.getStatus() == OrderStatus.PLACED) {
            order.setStatus(OrderStatus.CONFIRMED);
        }
        orderRepository.save(order);
        log.info("Order {} payment status set to {} (order status {})", orderId, target, order.getStatus());
    }
}
