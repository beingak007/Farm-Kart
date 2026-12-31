package com.farmkart.market_price.repository.entity;

import com.farmkart.starter.common.persistence.FkAuditableEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

/** An agricultural commodity (Onion, Tomato, Wheat, ...), as named by the source feed. */
@Entity
@Table(name = "commodities")
public class Commodity extends FkAuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "commodity_name", nullable = false, unique = true, length = 150)
    private String commodityName;

    @Column(name = "commodity_category", length = 100)
    private String commodityCategory;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public Long getId() { return id; }
    public String getCommodityName() { return commodityName; }
    public void setCommodityName(String commodityName) { this.commodityName = commodityName; }
    public String getCommodityCategory() { return commodityCategory; }
    public void setCommodityCategory(String commodityCategory) { this.commodityCategory = commodityCategory; }
    public Instant getCreatedAt() { return createdAt; }
}
