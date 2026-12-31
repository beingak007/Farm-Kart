package com.farmkart.framework.service.view;

import com.farmkart.framework.client.dto.GridViewMetadataDTO;
import com.farmkart.framework.client.enums.FkCardSlot;
import com.farmkart.framework.client.enums.FkViewType;
import com.farmkart.framework.repository.FrameworkModelRepository;
import com.farmkart.framework.repository.FrameworkViewRepository;
import com.farmkart.framework.repository.entity.FrameworkModel;
import com.farmkart.framework.repository.entity.FrameworkView;
import com.farmkart.framework.repository.entity.FrameworkViewField;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * CARD views (FARM-027): the metadata the renderer needs for an Airbnb-style
 * card collection — view type, layout options, and per-field card slots in
 * display order.
 */
class GridViewServiceCardViewTest {

    private final FrameworkModelRepository modelRepository = mock(FrameworkModelRepository.class);
    private final FrameworkViewRepository viewRepository = mock(FrameworkViewRepository.class);
    private final GridViewService service = new GridViewServiceImpl(modelRepository, viewRepository);

    @Test
    void cardViewMetadataCarriesLayoutAndSlots() {
        FrameworkView view = productCardView();
        when(viewRepository.findByModel_ModelNameAndViewName("product", "product_list"))
                .thenReturn(Optional.of(view));

        GridViewMetadataDTO dto = service.getGridViewMetadata("product", "product_list");

        assertThat(dto.viewType()).isEqualTo(FkViewType.CARD);
        assertThat(dto.cardColumns()).isEqualTo(4);
        assertThat(dto.imageAspectRatio()).isEqualTo("1:1");
        // columns sorted by sortOrder; each carries its card slot
        assertThat(dto.columns()).extracting(GridViewMetadataDTO.GridColumnDTO::fieldName)
                .containsExactly("images", "title", "price");
        assertThat(dto.columns()).extracting(GridViewMetadataDTO.GridColumnDTO::cardSlot)
                .containsExactly(FkCardSlot.IMAGE, FkCardSlot.TITLE, FkCardSlot.PRICE);
    }

    @Test
    void gridViewsAreUntouchedBySlotlessFields() {
        FrameworkView view = productCardView();
        view.setViewType(FkViewType.GRID);
        view.getFields().forEach(f -> f.setCardSlot(null));
        when(viewRepository.findByModel_ModelNameAndViewName("product", "product_list"))
                .thenReturn(Optional.of(view));

        GridViewMetadataDTO dto = service.getGridViewMetadata("product", "product_list");

        assertThat(dto.viewType()).isEqualTo(FkViewType.GRID);
        assertThat(dto.columns()).allSatisfy(column -> assertThat(column.cardSlot()).isNull());
    }

    private static FrameworkView productCardView() {
        FrameworkModel model = new FrameworkModel();
        model.setModelName("product");
        model.setDisplayName("Product");

        FrameworkView view = new FrameworkView();
        view.setModel(model);
        view.setViewName("product_list");
        view.setViewType(FkViewType.CARD);
        view.setCardColumns(4);
        view.setImageAspectRatio("1:1");

        view.getFields().add(field(view, "images", "Photos", "IMAGE", 0, FkCardSlot.IMAGE));
        view.getFields().add(field(view, "title", "Product Title", "STRING", 1, FkCardSlot.TITLE));
        view.getFields().add(field(view, "price", "Price", "DECIMAL", 2, FkCardSlot.PRICE));
        return view;
    }

    private static FrameworkViewField field(FrameworkView view, String name, String label,
                                            String dataType, int sortOrder, FkCardSlot slot) {
        FrameworkViewField field = new FrameworkViewField();
        field.setView(view);
        field.setFieldName(name);
        field.setDisplayLabel(label);
        field.setDataType(dataType);
        field.setSortOrder(sortOrder);
        field.setCardSlot(slot);
        return field;
    }
}
