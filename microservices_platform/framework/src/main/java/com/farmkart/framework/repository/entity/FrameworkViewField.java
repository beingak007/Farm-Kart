package com.farmkart.framework.repository.entity;

import com.farmkart.framework.client.enums.FkCardSlot;
import com.farmkart.starter.common.persistence.FkAuditableEntity;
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
import jakarta.persistence.Table;

@Entity
@Table(name = "fk_view_fields")
public class FrameworkViewField extends FkAuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "view_id", nullable = false)
    private FrameworkView view;

    @Column(name = "field_name", nullable = false)
    private String fieldName;

    @Column(name = "display_label", nullable = false)
    private String displayLabel;

    @Column(name = "data_type", nullable = false)
    private String dataType = "STRING";

    private boolean visible = true;
    private boolean searchable;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    /** Card anatomy slot for CARD views; null = not shown on the card. */
    @Enumerated(EnumType.STRING)
    @Column(name = "card_slot", length = 20)
    private FkCardSlot cardSlot;

    public Long getId() { return id; }
    public FrameworkView getView() { return view; }
    public void setView(FrameworkView view) { this.view = view; }
    public String getFieldName() { return fieldName; }
    public void setFieldName(String fieldName) { this.fieldName = fieldName; }
    public String getDisplayLabel() { return displayLabel; }
    public void setDisplayLabel(String displayLabel) { this.displayLabel = displayLabel; }
    public String getDataType() { return dataType; }
    public void setDataType(String dataType) { this.dataType = dataType; }
    public boolean isVisible() { return visible; }
    public void setVisible(boolean visible) { this.visible = visible; }
    public boolean isSearchable() { return searchable; }
    public void setSearchable(boolean searchable) { this.searchable = searchable; }
    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
    public FkCardSlot getCardSlot() { return cardSlot; }
    public void setCardSlot(FkCardSlot cardSlot) { this.cardSlot = cardSlot; }
}
