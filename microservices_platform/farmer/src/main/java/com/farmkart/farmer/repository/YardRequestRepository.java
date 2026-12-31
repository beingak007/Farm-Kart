package com.farmkart.farmer.repository;

import com.farmkart.farmer.client.enums.YardRequestStatus;
import com.farmkart.farmer.repository.entity.FarmerYardRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface YardRequestRepository extends JpaRepository<FarmerYardRequest, Long> {

    Page<FarmerYardRequest> findByFarmerIdOrderByRequestedAtDesc(Long farmerId, Pageable pageable);

    Page<FarmerYardRequest> findByStatusOrderByRequestedAtAsc(YardRequestStatus status, Pageable pageable);

    Page<FarmerYardRequest> findAllByOrderByRequestedAtDesc(Pageable pageable);
}
