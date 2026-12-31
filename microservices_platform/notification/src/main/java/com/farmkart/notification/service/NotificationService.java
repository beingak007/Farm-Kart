package com.farmkart.notification.service;

import com.farmkart.contracts.events.NotificationTriggeredEvent;
import com.farmkart.notification.client.dto.NotificationResponse;
import com.farmkart.notification.client.dto.SendNotificationRequest;
import com.farmkart.notification.client.enums.NotificationChannel;
import com.farmkart.notification.client.enums.NotificationStatus;
import com.farmkart.notification.client.enums.NotificationTemplateCodeEnum;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Service contract; the implementation logic lives in NotificationServiceImpl. */
public interface NotificationService {

    void sendDomainNotification(Long userId, NotificationChannel channel, String contact, NotificationTemplateCodeEnum templateCode, Map<String, String> templateVars);

    NotificationResponse send(SendNotificationRequest req);

    void onNotificationTriggered(NotificationTriggeredEvent event);

    Page<NotificationResponse> getByUser(Long userId, Pageable pageable);

    Page<NotificationResponse> getByStatus(NotificationStatus status, Pageable pageable);
}
