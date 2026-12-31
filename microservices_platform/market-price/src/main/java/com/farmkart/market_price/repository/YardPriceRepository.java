package com.farmkart.market_price.repository;

import com.farmkart.market_price.repository.entity.YardPrice;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface YardPriceRepository extends JpaRepository<YardPrice, Long> {

    Page<YardPrice> findByActiveTrueOrderByPublishedAtDesc(Pageable pageable);

    Page<YardPrice> findByMaterialNameIgnoreCaseAndActiveTrueOrderByPricePerUnitDesc(
            String materialName, Pageable pageable);

    Page<YardPrice> findByYardNameIgnoreCaseAndActiveTrueOrderByPublishedAtDesc(
            String yardName, Pageable pageable);

    List<YardPrice> findByYardNameIgnoreCaseAndMaterialNameIgnoreCaseAndActiveTrue(
            String yardName, String materialName);
}
