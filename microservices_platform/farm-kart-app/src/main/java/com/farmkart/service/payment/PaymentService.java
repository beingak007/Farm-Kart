package com.farmkart.service.payment;

import com.farmkart.client.dto.payment.PaymentResponse;
import com.farmkart.client.dto.payment.PaymentWebhookRequest;

/** Service contract; the implementation logic lives in PaymentServiceImpl. */
public interface PaymentService {

    PaymentResponse handleWebhook(PaymentWebhookRequest request);
}
