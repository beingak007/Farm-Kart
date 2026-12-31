package com.farmkart.market_price.repository;

import com.farmkart.market_price.repository.entity.MandiIngestionRun;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MandiIngestionRunRepository extends JpaRepository<MandiIngestionRun, Long> {

    Optional<MandiIngestionRun> findTopByStatusOrderByFinishedAtDesc(MandiIngestionRun.Status status);

    List<MandiIngestionRun> findTop20ByOrderByStartedAtDesc();
}
