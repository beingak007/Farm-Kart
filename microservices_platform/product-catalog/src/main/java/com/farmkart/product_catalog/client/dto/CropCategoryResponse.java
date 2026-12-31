package com.farmkart.product_catalog.client.dto;

import java.time.Instant;

/**
 * Crop category as exposed by the catalog API. Field names mirror the JSON
 * previously produced by serializing the entity, so the wire format is unchanged.
 */
public record CropCategoryResponse(
        Long id,
        String name,
        String slug,
        String description,
        Long parentCategoryId,
        String imageUrl,
        Boolean isActive,
        Instant createdAt
) {}
