package com.farmkart.service.seller;

import com.farmkart.starter.common.aop.FkAudit;
import com.farmkart.starter.common.exception.BusinessException;
import com.farmkart.client.dto.seller.SellerOnboardRequest;
import com.farmkart.client.dto.seller.SellerResponse;
import com.farmkart.trade.repository.entity.Seller;
import com.farmkart.trade.repository.SellerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SellerServiceImpl implements SellerService {

    private final SellerRepository sellerRepository;

    public SellerServiceImpl(SellerRepository sellerRepository) {
        this.sellerRepository = sellerRepository;
    }

    @Transactional("appPostgresTransactionManager")
    @FkAudit(action = "SELLER_ONBOARD")
    public SellerResponse onboard(SellerOnboardRequest request) {
        sellerRepository.findByUserId(request.userId()).ifPresent(v -> {
            throw new BusinessException("Seller profile already exists for this user");
        });

        Seller seller = new Seller();
        seller.setUserId(request.userId());
        seller.setFarmName(request.farmName());
        seller.setAddress(request.address());
        seller.setState(request.state());
        seller.setDistrict(request.district());
        seller.setPincode(request.pincode());
        seller.setBankAccount(request.bankAccount());
        seller.setIfsc(request.ifsc());
        seller.setKycDocumentUrl(request.kycDocumentUrl());
        sellerRepository.save(seller);
        return toResponse(seller);
    }

    public SellerResponse getById(Long id) {
        Seller seller = sellerRepository.findById(id)
                .orElseThrow(() -> new BusinessException(404, "Seller not found"));
        return toResponse(seller);
    }

    private SellerResponse toResponse(Seller seller) {
        return new SellerResponse(
                seller.getId(),
                seller.getUserId(),
                seller.getFarmName(),
                seller.getAddress(),
                seller.getState(),
                seller.getDistrict(),
                seller.getPincode(),
                seller.getStatus(),
                seller.getCreatedAt());
    }
}
