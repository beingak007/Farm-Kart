package com.farmkart.market_price.service;

import com.farmkart.market_price.client.dto.MandiLastSyncResponse;
import com.farmkart.market_price.repository.CommodityRepository;
import com.farmkart.market_price.repository.DistrictRepository;
import com.farmkart.market_price.repository.MandiIngestionRunRepository;
import com.farmkart.market_price.repository.MandiMarketRepository;
import com.farmkart.market_price.repository.MandiPriceRepository;
import com.farmkart.market_price.repository.StateRepository;
import com.farmkart.market_price.repository.entity.Commodity;
import com.farmkart.market_price.repository.entity.District;
import com.farmkart.market_price.repository.entity.MandiIngestionRun;
import com.farmkart.market_price.service.config.MandiIngestionProperties;
import com.farmkart.starter.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Read-side rules: name resolution, ambiguity handling and guard rails. */
class MandiPriceQueryServiceTest {

    private StateRepository stateRepo;
    private DistrictRepository districtRepo;
    private CommodityRepository commodityRepo;
    private MandiPriceRepository priceRepo;
    private MandiIngestionRunRepository runRepo;
    private MandiPriceQueryService service;

    @BeforeEach
    void setUp() {
        stateRepo = mock(StateRepository.class);
        districtRepo = mock(DistrictRepository.class);
        commodityRepo = mock(CommodityRepository.class);
        priceRepo = mock(MandiPriceRepository.class);
        runRepo = mock(MandiIngestionRunRepository.class);
        service = new MandiPriceQueryService(stateRepo, districtRepo,
                mock(MandiMarketRepository.class), commodityRepo, priceRepo, runRepo,
                new MandiIngestionProperties(true, "https://api.data.gov.in", "r", "k",
                        500, 40, 3, "AGMARKNET via data.gov.in", 5000, 30000, 3, 2000));
    }

    @Test
    void unknownCommodityIsA404WithGuidance() {
        when(commodityRepo.findByCommodityNameIgnoreCase(anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.districtWise("Unobtainium", null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("/api/v1/commodities");
    }

    @Test
    void ambiguousDistrictNameAsksForTheStateParameter() {
        when(commodityRepo.findByCommodityNameIgnoreCase(anyString()))
                .thenReturn(Optional.of(new Commodity()));
        when(districtRepo.findByDistrictNameIgnoreCase("Aurangabad"))
                .thenReturn(List.of(new District(), new District()));

        assertThatThrownBy(() -> service.marketWise("Aurangabad", null, "Onion"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("more than one state");
    }

    @Test
    void historyRejectsInvertedAndOversizedRanges() {
        assertThatThrownBy(() -> service.history("Pune", null, "Onion",
                LocalDate.of(2026, 12, 31), LocalDate.of(2026, 1, 1)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("before");

        assertThatThrownBy(() -> service.history("Pune", null, "Onion",
                LocalDate.of(2024, 1, 1), LocalDate.of(2026, 12, 31)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("limited");
    }

    @Test
    void compareGuardsItsDistrictList() {
        assertThatThrownBy(() -> service.compare("Onion", List.of()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("at least one");

        List<Long> tooMany = List.of(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L, 9L, 10L, 11L, 12L, 13L);
        assertThatThrownBy(() -> service.compare("Onion", tooMany))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("At most");
    }

    @Test
    void districtWiseWithoutDataReturnsEmptyInsteadOfInventingADate() {
        Commodity onion = new Commodity();
        when(commodityRepo.findByCommodityNameIgnoreCase("Onion")).thenReturn(Optional.of(onion));
        when(priceRepo.findLatestArrivalDateForCommodity(any())).thenReturn(null);

        assertThat(service.districtWise("Onion", null)).isEmpty();
    }

    @Test
    void lastSyncReportsFreshnessAndSource() {
        MandiIngestionRun run = new MandiIngestionRun();
        run.setFinishedAt(Instant.parse("2026-12-31T02:30:00Z"));
        when(runRepo.findTopByStatusOrderByFinishedAtDesc(MandiIngestionRun.Status.SUCCESS))
                .thenReturn(Optional.of(run));
        when(priceRepo.findLatestArrivalDate()).thenReturn(LocalDate.of(2026, 12, 31));

        MandiLastSyncResponse response = service.lastSync();

        assertThat(response.lastSuccessfulSyncAt()).isEqualTo(Instant.parse("2026-12-31T02:30:00Z"));
        assertThat(response.latestArrivalDate()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(response.source()).isEqualTo("AGMARKNET via data.gov.in");
    }
}
