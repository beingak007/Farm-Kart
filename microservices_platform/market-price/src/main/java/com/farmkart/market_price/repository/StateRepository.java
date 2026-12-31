package com.farmkart.market_price.repository;

import com.farmkart.market_price.repository.entity.State;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface StateRepository extends JpaRepository<State, Long> {

    List<State> findAllByOrderByStateNameAsc();

    Optional<State> findByStateNameIgnoreCase(String stateName);
}
