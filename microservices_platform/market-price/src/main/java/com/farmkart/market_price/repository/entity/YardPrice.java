package com.farmkart.market_price.repository.entity;

import com.farmkart.starter.common.persistence.FkAuditableEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * A buying price a yard publishes for a material (FARM-029): "Lasalgaon APMC
 * buys onion at 22.50/kg". Farmers browse these to decide where to send a
 * yard request. Only the latest publication per (yard, material) stays
 * {@code active}; republishing deactivates the previous row, keeping history.
 */
@Entity
@Table(name = "yard_prices")
public class YardPrice extends FkAuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "yard_name", nullable = false)
    private String yardName;

    @Column(name = "material_name", nullable = false)
    private String materialName;

    @Column(name = "unit", nullable = false, length = 30)
    private String unit;

    @Column(name = "price_per_unit", nullable = false, precision = 12, scale = 2)
    private BigDecimal pricePerUnit;

    @Column(name = "note", length = 500)
    private String note;

    @Column(name = "published_by_user_id", nullable = false)
    private Long publishedByUserId;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @CreationTimestamp
    @Column(name = "published_at", nullable = false, updatable = false)
    private Instant publishedAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Long getId() { return id; }

    public String getYardName() { return yardName; }
    public void setYardName(String yardName) { this.yardName = yardName; }

    public String getMaterialName() { return materialName; }
    public void setMaterialName(String materialName) { this.materialName = materialName; }

    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }

    public BigDecimal getPricePerUnit() { return pricePerUnit; }
    public void setPricePerUnit(BigDecimal pricePerUnit) { this.pricePerUnit = pricePerUnit; }

    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }

    public Long getPublishedByUserId() { return publishedByUserId; }
    public void setPublishedByUserId(Long publishedByUserId) { this.publishedByUserId = publishedByUserId; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public Instant getPublishedAt() { return publishedAt; }

    public Instant getUpdatedAt() { return updatedAt; }
}
