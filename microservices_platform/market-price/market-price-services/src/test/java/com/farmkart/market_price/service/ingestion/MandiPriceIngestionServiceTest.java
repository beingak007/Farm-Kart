package com.farmkart.market_price.service.ingestion;

import com.farmkart.market_price.client.dto.MandiSyncRunResponse;
import com.farmkart.market_price.repository.CommodityRepository;
import com.farmkart.market_price.repository.DistrictRepository;
import com.farmkart.market_price.repository.MandiIngestionRunRepository;
import com.farmkart.market_price.repository.MandiMarketRepository;
import com.farmkart.market_price.repository.MandiPriceRepository;
import com.farmkart.market_price.repository.StateRepository;
import com.farmkart.market_price.repository.entity.Commodity;
import com.farmkart.market_price.repository.entity.MandiIngestionRun;
import com.farmkart.market_price.repository.entity.MandiMarket;
import com.farmkart.market_price.repository.entity.MandiPrice;
import com.farmkart.market_price.service.config.MandiIngestionProperties;
import com.farmkart.starter.common.events.DomainEventPublisher;
import com.farmkart.starter.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * FARM-031 ingestion pipeline: validate → normalize → duplicate detection →
 * persist, with the data accuracy rules (no fabricated prices, no zero-filled
 * gaps, history only corrected inside the correction window) and run logging.
 */
class MandiPriceIngestionServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 31);
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private AgmarknetClient client;
    private StateRepository stateRepo;
    private DistrictRepository districtRepo;
    private MandiMarketRepository marketRepo;
    private CommodityRepository commodityRepo;
    private MandiPriceRepository priceRepo;
    private MandiIngestionRunRepository runRepo;
    private DomainEventPublisher eventPublisher;
    private MandiPriceIngestionService service;

    @BeforeEach
    void setUp() {
        client = mock(AgmarknetClient.class);
        stateRepo = mock(StateRepository.class);
        districtRepo = mock(DistrictRepository.class);
        marketRepo = mock(MandiMarketRepository.class);
        commodityRepo = mock(CommodityRepository.class);
        priceRepo = mock(MandiPriceRepository.class);
        runRepo = mock(MandiIngestionRunRepository.class);
        eventPublisher = mock(DomainEventPublisher.class);

        service = new MandiPriceIngestionService(client, properties("test-key"),
                stateRepo, districtRepo, marketRepo, commodityRepo, priceRepo, runRepo,
                eventPublisher, mock(PlatformTransactionManager.class));
        service.clock = Clock.fixed(ZonedDateTime.of(TODAY.atTime(9, 0), IST).toInstant(), IST);

        when(runRepo.save(any(MandiIngestionRun.class))).thenAnswer(inv -> inv.getArgument(0));
        when(stateRepo.findByStateNameIgnoreCase(anyString())).thenReturn(Optional.empty());
        when(stateRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(districtRepo.findByStateIdAndDistrictNameIgnoreCase(any(), anyString())).thenReturn(Optional.empty());
        when(districtRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(marketRepo.findByDistrictIdAndMarketNameIgnoreCase(any(), anyString())).thenReturn(Optional.empty());
        when(marketRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(commodityRepo.findByCommodityNameIgnoreCase(anyString())).thenReturn(Optional.empty());
        when(commodityRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(priceRepo.findByMarketIdAndCommodityIdAndVarietyAndGradeAndArrivalDate(
                any(), any(), anyString(), anyString(), any())).thenReturn(Optional.empty());
        when(priceRepo.save(any(MandiPrice.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private static MandiIngestionProperties properties(String apiKey) {
        return new MandiIngestionProperties(true, "https://api.data.gov.in",
                "resource-id", apiKey, 2, 5, 3, "AGMARKNET via data.gov.in",
                1000, 1000, 1, 10);
    }

    private static DataGovMandiRecord record(String commodity, String modal) {
        return new DataGovMandiRecord("Maharashtra", "Ratnagiri", "APMC Ratnagiri (Nachane) ",
                commodity, "Other", "Local", "31/12/2026", "6000", "7000", modal);
    }

    private static DataGovMandiPage page(int total, DataGovMandiRecord... records) {
        return new DataGovMandiPage(total, records.length, List.of(records));
    }

    @Test
    void insertsNewRecordsAndGrowsReferenceDataFromTheFeed() {
        when(client.fetchPage(anyInt(), anyInt())).thenReturn(page(1, record("Tomato", "6500")));

        MandiSyncRunResponse run = service.syncNow(MandiIngestionRun.TriggerType.MANUAL);

        assertThat(run.status()).isEqualTo("SUCCESS");
        assertThat(run.recordsFetched()).isEqualTo(1);
        assertThat(run.recordsInserted()).isEqualTo(1);
        ArgumentCaptor<MandiPrice> saved = ArgumentCaptor.forClass(MandiPrice.class);
        verify(priceRepo).save(saved.capture());
        // Market name trimmed, prices preserved, source stamped.
        assertThat(saved.getValue().getMarket().getMarketName()).isEqualTo("APMC Ratnagiri (Nachane)");
        assertThat(saved.getValue().getModalPrice()).isEqualByComparingTo("6500");
        assertThat(saved.getValue().getArrivalDate()).isEqualTo(TODAY);
        assertThat(saved.getValue().getSource()).isEqualTo("AGMARKNET via data.gov.in");
        verify(eventPublisher).publish(anyString(), anyString(), any());
    }

    @Test
    void rejectsRecordWithoutUsableModalPriceInsteadOfStoringZero() {
        when(client.fetchPage(anyInt(), anyInt()))
                .thenReturn(page(2, record("Tomato", ""), record("Brinjal", "0")));

        MandiSyncRunResponse run = service.syncNow(MandiIngestionRun.TriggerType.MANUAL);

        assertThat(run.recordsRejected()).isEqualTo(2);
        assertThat(run.recordsInserted()).isZero();
        verify(priceRepo, never()).save(any());
        verify(eventPublisher, never()).publish(anyString(), anyString(), any());
    }

    @Test
    void missingMinAndMaxStayNullNeverZero() {
        DataGovMandiRecord noMinMax = new DataGovMandiRecord("Maharashtra", "Pune", "Pune APMC",
                "Onion", "Red", "FAQ", "31/12/2026", "", null, "2200");
        when(client.fetchPage(anyInt(), anyInt())).thenReturn(page(1, noMinMax));

        service.syncNow(MandiIngestionRun.TriggerType.MANUAL);

        ArgumentCaptor<MandiPrice> saved = ArgumentCaptor.forClass(MandiPrice.class);
        verify(priceRepo).save(saved.capture());
        assertThat(saved.getValue().getMinPrice()).isNull();
        assertThat(saved.getValue().getMaxPrice()).isNull();
        assertThat(saved.getValue().getModalPrice()).isEqualByComparingTo("2200");
    }

    @Test
    void skipsExactDuplicateOfAnAlreadyStoredDay() {
        MandiPrice existing = existingPrice("6000", "7000", "6500", TODAY);
        when(priceRepo.findByMarketIdAndCommodityIdAndVarietyAndGradeAndArrivalDate(
                any(), any(), anyString(), anyString(), any())).thenReturn(Optional.of(existing));
        when(client.fetchPage(anyInt(), anyInt())).thenReturn(page(1, record("Tomato", "6500")));

        MandiSyncRunResponse run = service.syncNow(MandiIngestionRun.TriggerType.SCHEDULED);

        assertThat(run.recordsSkipped()).isEqualTo(1);
        assertThat(run.recordsInserted()).isZero();
        assertThat(run.recordsUpdated()).isZero();
        verify(priceRepo, never()).save(any());
    }

    @Test
    void appliesCorrectionWhenSourceRevisesARecentDay() {
        MandiPrice existing = existingPrice("6000", "7000", "6400", TODAY);
        when(priceRepo.findByMarketIdAndCommodityIdAndVarietyAndGradeAndArrivalDate(
                any(), any(), anyString(), anyString(), any())).thenReturn(Optional.of(existing));
        when(client.fetchPage(anyInt(), anyInt())).thenReturn(page(1, record("Tomato", "6500")));

        MandiSyncRunResponse run = service.syncNow(MandiIngestionRun.TriggerType.SCHEDULED);

        assertThat(run.recordsUpdated()).isEqualTo(1);
        assertThat(existing.getModalPrice()).isEqualByComparingTo("6500");
        verify(priceRepo).save(existing);
    }

    @Test
    void neverOverwritesHistoryOutsideTheCorrectionWindow() {
        LocalDate oldDay = TODAY.minusDays(30);
        MandiPrice existing = existingPrice("1000", "2000", "1500", oldDay);
        when(priceRepo.findByMarketIdAndCommodityIdAndVarietyAndGradeAndArrivalDate(
                any(), any(), anyString(), anyString(), any())).thenReturn(Optional.of(existing));
        DataGovMandiRecord revision = new DataGovMandiRecord("Maharashtra", "Ratnagiri",
                "APMC Ratnagiri (Nachane)", "Tomato", "Other", "Local",
                "01/12/2026", "900", "1900", "1400");
        when(client.fetchPage(anyInt(), anyInt())).thenReturn(page(1, revision));

        MandiSyncRunResponse run = service.syncNow(MandiIngestionRun.TriggerType.SCHEDULED);

        assertThat(run.recordsSkipped()).isEqualTo(1);
        assertThat(run.recordsUpdated()).isZero();
        assertThat(existing.getModalPrice()).isEqualByComparingTo("1500");
        verify(priceRepo, never()).save(any());
    }

    @Test
    void paginatesUntilTheReportedTotalIsReached() {
        when(client.fetchPage(0, 2)).thenReturn(page(3, record("Tomato", "6500"), record("Onion", "2000")));
        when(client.fetchPage(2, 2)).thenReturn(page(3, record("Potato", "1200")));

        MandiSyncRunResponse run = service.syncNow(MandiIngestionRun.TriggerType.MANUAL);

        assertThat(run.recordsFetched()).isEqualTo(3);
        assertThat(run.recordsInserted()).isEqualTo(3);
        verify(client).fetchPage(0, 2);
        verify(client).fetchPage(2, 2);
    }

    @Test
    void recordsPartialRunWhenTheSourceFailsMidway() {
        when(client.fetchPage(0, 2)).thenReturn(page(4, record("Tomato", "6500"), record("Onion", "2000")));
        when(client.fetchPage(2, 2)).thenThrow(new RuntimeException("upstream 502"));

        MandiSyncRunResponse run = service.syncNow(MandiIngestionRun.TriggerType.SCHEDULED);

        assertThat(run.status()).isEqualTo("PARTIAL");
        assertThat(run.recordsFetched()).isEqualTo(2);
        assertThat(run.errorMessage()).contains("upstream 502");
    }

    @Test
    void refusesToRunWithoutAnApiKey() {
        MandiPriceIngestionService noKey = new MandiPriceIngestionService(client, properties(""),
                stateRepo, districtRepo, marketRepo, commodityRepo, priceRepo, runRepo,
                eventPublisher, mock(PlatformTransactionManager.class));

        assertThatThrownBy(() -> noKey.syncNow(MandiIngestionRun.TriggerType.MANUAL))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("DATA_GOV_IN_API_KEY");
        verify(client, never()).fetchPage(anyInt(), anyInt());
    }

    @Test
    void parsesSourceDateFormatStrictly() {
        assertThat(MandiPriceIngestionService.parseDate("31/12/2026")).isEqualTo(TODAY);
        assertThat(MandiPriceIngestionService.parseDate("2026-12-31")).isEqualTo(TODAY);
        assertThat(MandiPriceIngestionService.parseDate("31/13/2026")).isNull();
        assertThat(MandiPriceIngestionService.parseDate("")).isNull();
        assertThat(MandiPriceIngestionService.parseDate(null)).isNull();
    }

    @Test
    void parsesPricesDefensively() {
        assertThat(MandiPriceIngestionService.parsePrice("6,500")).isEqualByComparingTo("6500");
        assertThat(MandiPriceIngestionService.parsePrice("6500.50")).isEqualByComparingTo("6500.50");
        assertThat(MandiPriceIngestionService.parsePrice("0")).isNull();
        assertThat(MandiPriceIngestionService.parsePrice("-10")).isNull();
        assertThat(MandiPriceIngestionService.parsePrice("NR")).isNull();
        assertThat(MandiPriceIngestionService.parsePrice(null)).isNull();
    }

    private static MandiPrice existingPrice(String min, String max, String modal, LocalDate date) {
        MandiPrice price = new MandiPrice();
        price.setMarket(new MandiMarket());
        price.setCommodity(new Commodity());
        price.setVariety("Other");
        price.setGrade("Local");
        price.setArrivalDate(date);
        price.setMinPrice(new BigDecimal(min));
        price.setMaxPrice(new BigDecimal(max));
        price.setModalPrice(new BigDecimal(modal));
        return price;
    }
}
