package com.farmkart.market_price.repository;

import com.farmkart.market_price.repository.entity.Commodity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CommodityRepository extends JpaRepository<Commodity, Long> {

    List<Commodity> findAllByOrderByCommodityNameAsc();

    Optional<Commodity> findByCommodityNameIgnoreCase(String commodityName);
}
