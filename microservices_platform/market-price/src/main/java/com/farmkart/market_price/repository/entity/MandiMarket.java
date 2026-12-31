package com.farmkart.market_price.repository.entity;

import com.farmkart.starter.common.persistence.FkAuditableEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

/** An APMC / mandi market inside a district; unique per (district, market_name). */
@Entity
@Table(name = "mandi_markets",
        uniqueConstraints = @UniqueConstraint(name = "uk_markets_district_name",
                columnNames = {"district_id", "market_name"}))
public class MandiMarket extends FkAuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "district_id", nullable = false)
    private District district;

    @Column(name = "market_name", nullable = false, length = 200)
    private String marketName;

    @Column(name = "market_code", length = 20)
    private String marketCode;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public Long getId() { return id; }
    public District getDistrict() { return district; }
    public void setDistrict(District district) { this.district = district; }
    public String getMarketName() { return marketName; }
    public void setMarketName(String marketName) { this.marketName = marketName; }
    public String getMarketCode() { return marketCode; }
    public void setMarketCode(String marketCode) { this.marketCode = marketCode; }
    public Instant getCreatedAt() { return createdAt; }
}
