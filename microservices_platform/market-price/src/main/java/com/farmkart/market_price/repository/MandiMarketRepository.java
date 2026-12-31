package com.farmkart.market_price.repository;

import com.farmkart.market_price.repository.entity.MandiMarket;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MandiMarketRepository extends JpaRepository<MandiMarket, Long> {

    List<MandiMarket> findByDistrictIdOrderByMarketNameAsc(Long districtId);

    Optional<MandiMarket> findByDistrictIdAndMarketNameIgnoreCase(Long districtId, String marketName);
}
