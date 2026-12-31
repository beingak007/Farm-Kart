package com.farmkart.market_price.service;

import com.farmkart.starter.common.aop.FkAudit;
import com.farmkart.market_price.client.dto.YardPricePublishRequest;
import com.farmkart.market_price.client.dto.YardPriceResponse;
import com.farmkart.market_price.repository.YardPriceRepository;
import com.farmkart.market_price.repository.entity.YardPrice;
import com.farmkart.starter.common.exception.BusinessException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Yard-published buying prices (FARM-029). A yard (DISTRIBUTOR user)
 * publishes what it pays per material; farmers — and guests — browse the
 * active board to decide where to send a yard request. Republishing the same
 * (yard, material) deactivates the previous row, so "the board" is always the
 * latest price per yard and material while history stays queryable.
 */
@Service
public class YardPriceServiceImpl implements YardPriceService {

    private final YardPriceRepository yardPriceRepo;

    public YardPriceServiceImpl(YardPriceRepository yardPriceRepo) {
        this.yardPriceRepo = yardPriceRepo;
    }

    @Transactional("appPostgresTransactionManager")
    @FkAudit(action = "YARD_PRICE_PUBLISH")
    public YardPriceResponse publish(Long publisherUserId, YardPricePublishRequest request) {
        if (publisherUserId == null) {
            throw new BusinessException(401, "Not authenticated");
        }
        yardPriceRepo.findByYardNameIgnoreCaseAndMaterialNameIgnoreCaseAndActiveTrue(
                        request.yardName(), request.materialName())
                .forEach(previous -> {
                    previous.setActive(false);
                    yardPriceRepo.save(previous);
                });

        YardPrice price = new YardPrice();
        price.setYardName(request.yardName());
        price.setMaterialName(request.materialName());
        price.setUnit(request.unit());
        price.setPricePerUnit(request.pricePerUnit());
        price.setNote(request.note());
        price.setPublishedByUserId(publisherUserId);
        return toResponse(yardPriceRepo.save(price));
    }

    /** The active price board; filter by material (best price first) or yard. */
    @Transactional(value = "appPostgresTransactionManager", readOnly = true)
    public Page<YardPriceResponse> board(String materialName, String yardName, Pageable pageable) {
        Page<YardPrice> page;
        if (materialName != null && !materialName.isBlank()) {
            page = yardPriceRepo.findByMaterialNameIgnoreCaseAndActiveTrueOrderByPricePerUnitDesc(
                    materialName.trim(), pageable);
        } else if (yardName != null && !yardName.isBlank()) {
            page = yardPriceRepo.findByYardNameIgnoreCaseAndActiveTrueOrderByPublishedAtDesc(
                    yardName.trim(), pageable);
        } else {
            page = yardPriceRepo.findByActiveTrueOrderByPublishedAtDesc(pageable);
        }
        return page.map(this::toResponse);
    }

    private YardPriceResponse toResponse(YardPrice p) {
        return new YardPriceResponse(
                p.getId(), p.getYardName(), p.getMaterialName(), p.getUnit(),
                p.getPricePerUnit(), p.getNote(), p.isActive(), p.getPublishedAt());
    }
}
