package com.farmkart.service.catalog;

import com.farmkart.client.dto.catalog.CreateProductRequest;
import com.farmkart.client.dto.catalog.ProductResponse;
import java.math.BigDecimal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Service contract; the implementation logic lives in ProductServiceImpl. */
public interface ProductService {

    ProductResponse create(CreateProductRequest request);

    ProductResponse getById(Long id);

    Page<ProductResponse> search( String q, Long categoryId, BigDecimal minPrice, BigDecimal maxPrice, Boolean organic, Pageable pageable);
}
