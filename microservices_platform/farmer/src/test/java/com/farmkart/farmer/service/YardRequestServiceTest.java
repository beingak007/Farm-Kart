package com.farmkart.farmer.service;

import com.farmkart.farmer.client.dto.YardRequestCreateRequest;
import com.farmkart.farmer.client.dto.YardRequestResponse;
import com.farmkart.farmer.client.enums.YardRequestStatus;
import com.farmkart.farmer.repository.FarmerRepository;
import com.farmkart.farmer.repository.YardRequestRepository;
import com.farmkart.farmer.repository.entity.Farmer;
import com.farmkart.farmer.repository.entity.FarmerYardRequest;
import com.farmkart.starter.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The yard-request lifecycle (FARM-028): the farmer offers, the yard decides,
 * and material moves only after acceptance.
 */
class YardRequestServiceTest {

    private static final long CALLER_USER_ID = 11L;
    private static final long FARMER_ID = 5L;

    private YardRequestRepository requestRepo;
    private FarmerRepository farmerRepo;
    private YardRequestService service;

    @BeforeEach
    void setUp() {
        requestRepo = mock(YardRequestRepository.class);
        farmerRepo = mock(FarmerRepository.class);
        service = new YardRequestServiceImpl(requestRepo, farmerRepo);
        when(requestRepo.save(any(FarmerYardRequest.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void createStartsPendingForTheCallersFarmerProfile() {
        knownFarmer();

        YardRequestResponse response = service.create(CALLER_USER_ID, offer());

        ArgumentCaptor<FarmerYardRequest> saved = ArgumentCaptor.forClass(FarmerYardRequest.class);
        verify(requestRepo).save(saved.capture());
        assertThat(saved.getValue().getFarmerId()).isEqualTo(FARMER_ID);
        assertThat(response.status()).isEqualTo(YardRequestStatus.PENDING);
        assertThat(response.materialName()).isEqualTo("Onion");
        assertThat(response.expectedPrice()).isEqualByComparingTo("22.50");
    }

    @Test
    void createWithoutFarmerProfileIs404() {
        when(farmerRepo.findByUserId(CALLER_USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(CALLER_USER_ID, offer()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("farmer profile");
        verify(requestRepo, never()).save(any());
    }

    @Test
    void yardAcceptsAPendingRequest() {
        existingRequest(YardRequestStatus.PENDING);

        YardRequestResponse response = service.accept(1L, "Gate 3, before 10am");

        assertThat(response.status()).isEqualTo(YardRequestStatus.ACCEPTED);
        assertThat(response.decisionNote()).isEqualTo("Gate 3, before 10am");
        assertThat(response.decidedAt()).isNotNull();
    }

    @Test
    void decidedRequestsCannotBeDecidedAgain() {
        existingRequest(YardRequestStatus.ACCEPTED);

        assertThatThrownBy(() -> service.reject(1L, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("already decided");
    }

    @Test
    void materialMovesOnlyAfterAcceptance() {
        knownFarmer();
        existingRequest(YardRequestStatus.PENDING);

        // the core rule: a PENDING (not yet accepted) request cannot be completed
        assertThatThrownBy(() -> service.complete(1L, CALLER_USER_ID))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("after the yard accepts");
    }

    @Test
    void acceptedRequestCompletesWithTimestamp() {
        knownFarmer();
        existingRequest(YardRequestStatus.ACCEPTED);

        YardRequestResponse response = service.complete(1L, CALLER_USER_ID);

        assertThat(response.status()).isEqualTo(YardRequestStatus.COMPLETED);
        assertThat(response.completedAt()).isNotNull();
    }

    @Test
    void farmersCannotTouchAnotherFarmersRequest() {
        Farmer otherFarmer = new Farmer();
        setId(otherFarmer, 99L);
        when(farmerRepo.findByUserId(CALLER_USER_ID)).thenReturn(Optional.of(otherFarmer));
        existingRequest(YardRequestStatus.PENDING);

        assertThatThrownBy(() -> service.cancel(1L, CALLER_USER_ID))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("another farmer");
    }

    @Test
    void cancelWorksOnlyWhilePending() {
        knownFarmer();
        existingRequest(YardRequestStatus.ACCEPTED);

        assertThatThrownBy(() -> service.cancel(1L, CALLER_USER_ID))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("pending");
    }

    // ── helpers ─────────────────────────────────────────────────────────────

    private static YardRequestCreateRequest offer() {
        return new YardRequestCreateRequest(
                "Onion", new BigDecimal("750.5"), "kg", new BigDecimal("22.50"),
                "Lasalgaon APMC Yard", "Can deliver within 2 days");
    }

    private void knownFarmer() {
        Farmer farmer = new Farmer();
        setId(farmer, FARMER_ID);
        when(farmerRepo.findByUserId(CALLER_USER_ID)).thenReturn(Optional.of(farmer));
    }

    private void existingRequest(YardRequestStatus status) {
        FarmerYardRequest request = new FarmerYardRequest();
        request.setFarmerId(FARMER_ID);
        request.setMaterialName("Onion");
        request.setQuantity(new BigDecimal("750.5"));
        request.setUnit("kg");
        request.setExpectedPrice(new BigDecimal("22.50"));
        request.setYardName("Lasalgaon APMC Yard");
        request.setStatus(status);
        when(requestRepo.findById(1L)).thenReturn(Optional.of(request));
    }

    /** Entities expose no id setter (JPA-generated); tests set it reflectively. */
    private static void setId(Object entity, Long id) {
        try {
            var field = entity.getClass().getDeclaredField("id");
            field.setAccessible(true);
            field.set(entity, id);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
