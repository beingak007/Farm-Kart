package com.farmkart.farmer.service;

import com.farmkart.farmer.client.dto.YardRequestCreateRequest;
import com.farmkart.farmer.client.dto.YardRequestResponse;
import com.farmkart.farmer.client.enums.YardRequestStatus;
import com.farmkart.farmer.repository.FarmerRepository;
import com.farmkart.farmer.repository.YardRequestRepository;
import com.farmkart.farmer.repository.entity.Farmer;
import com.farmkart.farmer.repository.entity.FarmerYardRequest;
import com.farmkart.starter.common.exception.BusinessException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Farmer → yard delivery requests (FARM-028). The flow the states enforce:
 * the farmer offers material at an expected price, the yard accepts or
 * rejects, and only after acceptance does the farmer take the material to the
 * yard (COMPLETED is reachable from ACCEPTED alone).
 */
@Service
public class YardRequestServiceImpl implements YardRequestService {

    private final YardRequestRepository requestRepo;
    private final FarmerRepository farmerRepo;

    public YardRequestServiceImpl(YardRequestRepository requestRepo, FarmerRepository farmerRepo) {
        this.requestRepo = requestRepo;
        this.farmerRepo = farmerRepo;
    }

    /** The caller (an authenticated farmer user) offers material to a yard. */
    @Transactional("appPostgresTransactionManager")
    public YardRequestResponse create(Long callerUserId, YardRequestCreateRequest request) {
        Farmer farmer = requireFarmerProfile(callerUserId);

        FarmerYardRequest entity = new FarmerYardRequest();
        entity.setFarmerId(farmer.getId());
        entity.setMaterialName(request.materialName());
        entity.setQuantity(request.quantity());
        entity.setUnit(request.unit());
        entity.setExpectedPrice(request.expectedPrice());
        entity.setYardName(request.yardName());
        entity.setNote(request.note());
        return toResponse(requestRepo.save(entity));
    }

    @Transactional(value = "appPostgresTransactionManager", readOnly = true)
    public Page<YardRequestResponse> myRequests(Long callerUserId, Pageable pageable) {
        Farmer farmer = requireFarmerProfile(callerUserId);
        return requestRepo.findByFarmerIdOrderByRequestedAtDesc(farmer.getId(), pageable)
                .map(this::toResponse);
    }

    /** The yard's inbox: oldest pending offers first. */
    @Transactional(value = "appPostgresTransactionManager", readOnly = true)
    public Page<YardRequestResponse> pending(Pageable pageable) {
        return requestRepo.findByStatusOrderByRequestedAtAsc(YardRequestStatus.PENDING, pageable)
                .map(this::toResponse);
    }

    /** Everything farmers have published, newest first; optionally one status. */
    @Transactional(value = "appPostgresTransactionManager", readOnly = true)
    public Page<YardRequestResponse> browse(YardRequestStatus status, Pageable pageable) {
        Page<FarmerYardRequest> page = status != null
                ? requestRepo.findByStatusOrderByRequestedAtAsc(status, pageable)
                : requestRepo.findAllByOrderByRequestedAtDesc(pageable);
        return page.map(this::toResponse);
    }

    /** Yard side: agree to the offer — from now on the farmer may bring the material. */
    @Transactional("appPostgresTransactionManager")
    public YardRequestResponse accept(Long requestId, String note) {
        return decide(requestId, YardRequestStatus.ACCEPTED, note);
    }

    /** Yard side: decline the offer. */
    @Transactional("appPostgresTransactionManager")
    public YardRequestResponse reject(Long requestId, String note) {
        return decide(requestId, YardRequestStatus.REJECTED, note);
    }

    /** Farmer side: withdraw an offer the yard has not decided yet. */
    @Transactional("appPostgresTransactionManager")
    public YardRequestResponse cancel(Long requestId, Long callerUserId) {
        FarmerYardRequest request = requireOwnRequest(requestId, callerUserId);
        if (request.getStatus() != YardRequestStatus.PENDING) {
            throw new BusinessException(409,
                    "Only a pending request can be cancelled (current status: " + request.getStatus() + ")");
        }
        request.setStatus(YardRequestStatus.CANCELLED);
        return toResponse(requestRepo.save(request));
    }

    /**
     * Farmer side: material delivered to the yard. Allowed only after the
     * yard accepted — the rule the whole flow exists for.
     */
    @Transactional("appPostgresTransactionManager")
    public YardRequestResponse complete(Long requestId, Long callerUserId) {
        FarmerYardRequest request = requireOwnRequest(requestId, callerUserId);
        if (request.getStatus() != YardRequestStatus.ACCEPTED) {
            throw new BusinessException(409,
                    "Material can be delivered only after the yard accepts (current status: "
                            + request.getStatus() + ")");
        }
        request.setStatus(YardRequestStatus.COMPLETED);
        request.setCompletedAt(Instant.now());
        return toResponse(requestRepo.save(request));
    }

    private YardRequestResponse decide(Long requestId, YardRequestStatus decision, String note) {
        FarmerYardRequest request = requireRequest(requestId);
        if (request.getStatus() != YardRequestStatus.PENDING) {
            throw new BusinessException(409,
                    "Request already decided (current status: " + request.getStatus() + ")");
        }
        request.setStatus(decision);
        request.setDecisionNote(note);
        request.setDecidedAt(Instant.now());
        return toResponse(requestRepo.save(request));
    }

    private FarmerYardRequest requireRequest(Long requestId) {
        return requestRepo.findById(requestId)
                .orElseThrow(() -> new BusinessException(404, "Yard request not found: " + requestId));
    }

    private FarmerYardRequest requireOwnRequest(Long requestId, Long callerUserId) {
        FarmerYardRequest request = requireRequest(requestId);
        Farmer farmer = requireFarmerProfile(callerUserId);
        if (!request.getFarmerId().equals(farmer.getId())) {
            throw new BusinessException(403, "This yard request belongs to another farmer");
        }
        return request;
    }

    private Farmer requireFarmerProfile(Long callerUserId) {
        if (callerUserId == null) {
            throw new BusinessException(401, "Not authenticated");
        }
        return farmerRepo.findByUserId(callerUserId)
                .orElseThrow(() -> new BusinessException(404,
                        "No farmer profile for the current user; onboard first"));
    }

    private YardRequestResponse toResponse(FarmerYardRequest r) {
        return new YardRequestResponse(
                r.getId(), r.getFarmerId(), r.getMaterialName(), r.getQuantity(), r.getUnit(),
                r.getExpectedPrice(), r.getYardName(), r.getNote(), r.getStatus(),
                r.getDecisionNote(), r.getRequestedAt(), r.getDecidedAt(), r.getCompletedAt());
    }
}
