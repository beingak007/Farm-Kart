package com.farmkart.market_price.repository;

import com.farmkart.market_price.repository.entity.District;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DistrictRepository extends JpaRepository<District, Long> {

    List<District> findByStateIdOrderByDistrictNameAsc(Long stateId);

    Optional<District> findByStateIdAndDistrictNameIgnoreCase(Long stateId, String districtName);

    /** A district name alone may be ambiguous (e.g. Aurangabad exists in two states). */
    List<District> findByDistrictNameIgnoreCase(String districtName);
}
