package com.farmkart.warehouse.service;

import com.farmkart.warehouse.client.dto.BookWarehouseRequest;
import com.farmkart.warehouse.client.dto.NearbyWarehouseResponse;
import com.farmkart.warehouse.client.dto.SmartBookWarehouseRequest;
import com.farmkart.warehouse.client.dto.SmartBookWarehouseResponse;
import com.farmkart.warehouse.client.dto.WarehouseResponse;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Service contract; the implementation logic lives in WarehouseServiceImpl. */
public interface WarehouseService {

    Page<WarehouseResponse> listByState(String state, Pageable pageable);

    List<WarehouseResponse> findAvailable(String state, double tons);

    List<NearbyWarehouseResponse> findNearby(double lat, double lng, double tons, java.time.LocalDate startDate, java.time.LocalDate endDate, Double radiusKm);

    SmartBookWarehouseResponse smartBook(SmartBookWarehouseRequest req);

    Long book(BookWarehouseRequest req);
}
