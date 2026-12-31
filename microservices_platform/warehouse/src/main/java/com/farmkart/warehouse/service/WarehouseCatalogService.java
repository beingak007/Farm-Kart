package com.farmkart.warehouse.service;

import com.farmkart.warehouse.client.dto.AddWarehousePhotoRequest;
import com.farmkart.warehouse.client.dto.WarehouseCommentRequest;
import com.farmkart.warehouse.client.dto.WarehouseCommentResponse;
import com.farmkart.warehouse.client.dto.WarehouseDetailResponse;
import com.farmkart.warehouse.client.dto.WarehousePhotoResponse;
import com.farmkart.warehouse.client.dto.WarehouseRatingRequest;
import com.farmkart.warehouse.client.dto.WarehouseRatingResponse;

/** Service contract; the implementation logic lives in WarehouseCatalogServiceImpl. */
public interface WarehouseCatalogService {

    WarehouseDetailResponse getDetail(Long warehouseId);

    WarehousePhotoResponse addPhoto(Long warehouseId, AddWarehousePhotoRequest req);

    WarehouseRatingResponse addRating(Long warehouseId, WarehouseRatingRequest req);

    WarehouseCommentResponse addComment(Long warehouseId, WarehouseCommentRequest req);

    double averageRating(Long warehouseId);
}
