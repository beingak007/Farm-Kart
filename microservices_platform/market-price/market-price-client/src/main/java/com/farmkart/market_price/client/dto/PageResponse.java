package com.farmkart.market_price.client.dto;

import java.util.List;

/** Pagination envelope: items plus the paging coordinates the UI needs. */
public record PageResponse<T>(
        List<T> items,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
    public static <T> PageResponse<T> of(List<T> items, int page, int size, long totalElements) {
        int totalPages = size > 0 ? (int) Math.ceil((double) totalElements / size) : 0;
        return new PageResponse<>(items, page, size, totalElements, totalPages);
    }
}
