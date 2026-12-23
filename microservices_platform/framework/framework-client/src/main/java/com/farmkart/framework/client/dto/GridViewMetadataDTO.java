package com.farmkart.framework.client.dto;

import com.farmkart.framework.client.enums.FkCardSlot;
import com.farmkart.framework.client.enums.FkDataType;
import com.farmkart.framework.client.enums.FkViewType;

import java.util.List;
import java.util.Map;

/**
 * Full rendering metadata for a view. Despite the historical name it covers
 * every collection view type: when {@code viewType} is {@code CARD} the
 * renderer lays records out as Airbnb-style cards using {@code cardColumns},
 * {@code imageAspectRatio} and each column's {@code cardSlot}; for
 * {@code GRID} those are simply ignored.
 */
public record GridViewMetadataDTO(
        Long id,
        Long modelId,
        String viewName,
        FkViewType viewType,
        boolean multiSelect,
        boolean editable,
        boolean hideHeaders,
        int rowHeight,
        int pageLimit,
        String paginationType,
        int cardColumns,
        String imageAspectRatio,
        Map<String, Object> config,
        List<GridColumnDTO> columns
) {
    public record GridColumnDTO(
            String fieldName,
            String displayLabel,
            FkDataType dataType,
            boolean visible,
            boolean searchable,
            int sortOrder,
            FkCardSlot cardSlot
    ) {
    }
}
