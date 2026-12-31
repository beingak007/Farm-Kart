package com.farmkart.product_catalog.service;

import com.farmkart.product_catalog.client.dto.CreateCategoryRequest;
import com.farmkart.product_catalog.client.dto.CreateCropRequest;
import com.farmkart.product_catalog.client.dto.CropCategoryResponse;
import com.farmkart.product_catalog.client.dto.CropResponse;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Service contract; the implementation logic lives in CropCatalogServiceImpl. */
public interface CropCatalogService {

    Long createCategory(CreateCategoryRequest req);

    List<CropCategoryResponse> listActiveCategories();

    CropResponse createCrop(CreateCropRequest req);

    CropResponse getById(Long cropId);

    CropResponse getBySlug(String slug);

    Page<CropResponse> search(String query, Pageable pageable);

    Page<CropResponse> listByCategory(Long categoryId, Pageable pageable);

    Page<CropResponse> listOrganic(Pageable pageable);
}
