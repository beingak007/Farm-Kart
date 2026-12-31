package com.farmkart.service.notification;

import com.farmkart.client.dto.notification.SendNotificationRequest;

/** Service contract; the implementation logic lives in NotificationServiceImpl. */
public interface NotificationService {

    Long send(SendNotificationRequest request);
}
