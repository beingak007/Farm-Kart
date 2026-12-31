package com.farmkart.framework.repository.entity;

import com.farmkart.framework.client.enums.FkViewType;
import com.farmkart.starter.common.persistence.FkAuditableEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Entity
@Table(name = "fk_views",
       uniqueConstraints = @UniqueConstraint(columnNames = {"model_id", "view_name"}))
public class FrameworkView extends FkAuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "model_id", nullable = false)
    private FrameworkModel model;

    @Column(name = "view_name", nullable = false)
    private String viewName;

    @Enumerated(EnumType.STRING)
    @Column(name = "view_type", nullable = false)
    private FkViewType viewType = FkViewType.GRID;

    // ── Grid-level behaviour ───────────────────────────────────────────────
    @Column(name = "multi_select")
    private boolean multiSelect;

    @Column(name = "is_editable")
    private boolean editable;

    @Column(name = "hide_headers")
    private boolean hideHeaders;

    @Column(name = "row_height")
    private int rowHeight = 40;

    @Column(name = "page_limit")
    private int pageLimit = 25;

    /** INFINITE_SCROLL | SERVER_SIDE | CLIENT_SIDE */
    @Column(name = "pagination_type")
    private String paginationType = "SERVER_SIDE";

    // ── Card-level behaviour (view_type = CARD, Airbnb-style) ──────────────
    /** Cards per row on a desktop layout; the renderer adapts down responsively. */
    @Column(name = "card_columns")
    private int cardColumns = 3;

    /** Cover image aspect ratio, e.g. 4:3 (Airbnb-like), 1:1, 16:9. */
    @Column(name = "image_aspect_ratio")
    private String imageAspectRatio = "4:3";

    /** Free-form JSON blob for extra config (filters presets, etc.). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb", nullable = false)
    private Map<String, Object> config = new HashMap<>();

    /** View-field definitions used for grid column metadata. */
    @OneToMany(mappedBy = "view", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder ASC")
    private List<FrameworkViewField> fields = new ArrayList<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Long getId() { return id; }

    public FrameworkModel getModel() { return model; }
    public void setModel(FrameworkModel model) { this.model = model; }

    public String getViewName() { return viewName; }
    public void setViewName(String viewName) { this.viewName = viewName; }

    public FkViewType getViewType() { return viewType; }
    public void setViewType(FkViewType viewType) { this.viewType = viewType; }

    public boolean isMultiSelect() { return multiSelect; }
    public void setMultiSelect(boolean multiSelect) { this.multiSelect = multiSelect; }

    public boolean isEditable() { return editable; }
    public void setEditable(boolean editable) { this.editable = editable; }

    public boolean isHideHeaders() { return hideHeaders; }
    public void setHideHeaders(boolean hideHeaders) { this.hideHeaders = hideHeaders; }

    public int getRowHeight() { return rowHeight; }
    public void setRowHeight(int rowHeight) { this.rowHeight = rowHeight; }

    public int getPageLimit() { return pageLimit; }
    public void setPageLimit(int pageLimit) { this.pageLimit = pageLimit; }

    public String getPaginationType() { return paginationType; }
    public void setPaginationType(String paginationType) { this.paginationType = paginationType; }

    public int getCardColumns() { return cardColumns; }
    public void setCardColumns(int cardColumns) { this.cardColumns = cardColumns; }

    public String getImageAspectRatio() { return imageAspectRatio; }
    public void setImageAspectRatio(String imageAspectRatio) { this.imageAspectRatio = imageAspectRatio; }

    public Map<String, Object> getConfig() { return config; }
    public void setConfig(Map<String, Object> config) { this.config = config; }

    public List<FrameworkViewField> getFields() { return fields; }
}
