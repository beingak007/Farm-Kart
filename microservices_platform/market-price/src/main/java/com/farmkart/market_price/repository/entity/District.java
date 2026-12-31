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

/** A district inside a state; unique per (state, district_name). */
@Entity
@Table(name = "districts",
        uniqueConstraints = @UniqueConstraint(name = "uk_districts_state_name",
                columnNames = {"state_id", "district_name"}))
public class District extends FkAuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "state_id", nullable = false)
    private State state;

    @Column(name = "district_name", nullable = false, length = 120)
    private String districtName;

    @Column(name = "district_code", length = 10)
    private String districtCode;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public Long getId() { return id; }
    public State getState() { return state; }
    public void setState(State state) { this.state = state; }
    public String getDistrictName() { return districtName; }
    public void setDistrictName(String districtName) { this.districtName = districtName; }
    public String getDistrictCode() { return districtCode; }
    public void setDistrictCode(String districtCode) { this.districtCode = districtCode; }
    public Instant getCreatedAt() { return createdAt; }
}
