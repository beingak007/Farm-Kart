package com.farmkart.warehouse.service;

import com.farmkart.warehouse.client.dto.BookingLiveLocationResponse;
import com.farmkart.warehouse.client.dto.PostBookingLocationRequest;
import com.farmkart.warehouse.repository.entity.Warehouse;
import com.farmkart.warehouse.repository.entity.WarehouseBooking;

/** Service contract; the implementation logic lives in WarehouseLocationServiceImpl. */
public interface WarehouseLocationService {

    void publishInitialLocation(WarehouseBooking booking, Warehouse warehouse, String farmerContact);

    BookingLiveLocationResponse updateLocation(Long bookingId, PostBookingLocationRequest req);

    BookingLiveLocationResponse getLiveLocation(Long bookingId);

    BookingLiveLocationResponse getLiveLocationForFarmer(Long farmerId);

    void saveLiveAndPublish(Long bookingId, Long warehouseId, Long farmerId, String warehouseName, double lat, double lng, String farmerContact);
}
