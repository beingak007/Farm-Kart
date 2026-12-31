package com.farmkart.warehouse.service;

/** Service contract; the implementation logic lives in WarehouseS3ServiceImpl. */
public interface WarehouseS3Service {

    String presignedUrl(String key);

    void upload(String key, byte[] data, String contentType);
}
