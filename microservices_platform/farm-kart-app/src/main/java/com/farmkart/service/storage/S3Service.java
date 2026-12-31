package com.farmkart.service.storage;

/** Service contract; the implementation logic lives in S3ServiceImpl. */
public interface S3Service {

    void upload(String key, byte[] data, String contentType);

    String presignedUrl(String key);
}
