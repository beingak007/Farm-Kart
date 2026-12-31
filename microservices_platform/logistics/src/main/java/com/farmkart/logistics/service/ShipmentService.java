package com.farmkart.logistics.service;

import com.farmkart.logistics.client.dto.CreateShipmentRequest;
import com.farmkart.logistics.client.dto.ShipmentResponse;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Service contract; the implementation logic lives in ShipmentServiceImpl. */
public interface ShipmentService {

    ShipmentResponse createShipment(CreateShipmentRequest req);

    ShipmentResponse track(String trackingNumber);

    List<ShipmentResponse> getByOrderId(Long orderId);

    Page<ShipmentResponse> listByStatus(String status, Pageable pageable);

    ShipmentResponse updateStatus(Long shipmentId, String newStatus);
}
