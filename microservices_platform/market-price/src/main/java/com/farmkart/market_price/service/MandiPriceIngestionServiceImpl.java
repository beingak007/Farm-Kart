package com.farmkart.market_price.service;

import com.farmkart.starter.common.aop.FkAudit;
import com.farmkart.contracts.events.FkBaseEvent;
import com.farmkart.contracts.events.FkTopics;
import com.farmkart.market_price.client.dto.MandiSyncRunResponse;
import com.farmkart.market_price.constants.MarketPriceServiceConstants;
import com.farmkart.market_price.repository.CommodityRepository;
import com.farmkart.market_price.repository.DistrictRepository;
import com.farmkart.market_price.repository.MandiIngestionRunRepository;
import com.farmkart.market_price.repository.MandiMarketRepository;
import com.farmkart.market_price.repository.MandiPriceRepository;
import com.farmkart.market_price.repository.StateRepository;
import com.farmkart.market_price.repository.entity.Commodity;
import com.farmkart.market_price.repository.entity.District;
import com.farmkart.market_price.repository.entity.MandiIngestionRun;
import com.farmkart.market_price.repository.entity.MandiMarket;
import com.farmkart.market_price.repository.entity.MandiPrice;
import com.farmkart.market_price.repository.entity.State;
import com.farmkart.starter.common.events.DomainEventPublisher;
import com.farmkart.starter.common.exception.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * Ingestion pipeline for the daily AGMARKNET mandi price feed:
 * fetch page → validate → normalize → resolve reference rows → duplicate
 * detection → persist, with every run logged in {@code mandi_ingestion_runs}.
 *
 * <p>Data accuracy rules (FARM-031):
 * <ul>
 *   <li>No fabricated prices: a record without a parseable positive modal
 *       price is rejected, never zero-filled. Missing min/max stay NULL.</li>
 *   <li>Original source values are preserved (trimmed only).</li>
 *   <li>Correction policy: a re-reported (market, commodity, variety, grade,
 *       arrival_date) row is updated only while the arrival date is within
 *       {@code correctionWindowDays} of today; older history is never
 *       overwritten.</li>
 * </ul>
 */
@Service
public class MandiPriceIngestionServiceImpl implements MandiPriceIngestionService {

    private static final Logger log = LoggerFactory.getLogger(MandiPriceIngestionServiceImpl.class);

    private static final DateTimeFormatter SOURCE_DATE = DateTimeFormatter
            .ofPattern("dd/MM/uuuu", Locale.ROOT).withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter ISO_DATE = DateTimeFormatter
            .ofPattern("uuuu-MM-dd", Locale.ROOT).withResolverStyle(ResolverStyle.STRICT);
    private static final LocalDate OLDEST_PLAUSIBLE_DATE = LocalDate.of(2000, 1, 1);
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private final AgmarknetClient client;
    private final MandiIngestionProperties props;
    private final StateRepository stateRepository;
    private final DistrictRepository districtRepository;
    private final MandiMarketRepository marketRepository;
    private final CommodityRepository commodityRepository;
    private final MandiPriceRepository priceRepository;
    private final MandiIngestionRunRepository runRepository;
    private final DomainEventPublisher eventPublisher;
    private final TransactionTemplate transactionTemplate;

    /** Package-private so tests can pin "today" for the correction window. */
    Clock clock = Clock.system(IST);

    public MandiPriceIngestionServiceImpl(AgmarknetClient client,
                                      MandiIngestionProperties props,
                                      StateRepository stateRepository,
                                      DistrictRepository districtRepository,
                                      MandiMarketRepository marketRepository,
                                      CommodityRepository commodityRepository,
                                      MandiPriceRepository priceRepository,
                                      MandiIngestionRunRepository runRepository,
                                      DomainEventPublisher eventPublisher,
                                      PlatformTransactionManager transactionManager) {
        this.client = client;
        this.props = props;
        this.stateRepository = stateRepository;
        this.districtRepository = districtRepository;
        this.marketRepository = marketRepository;
        this.commodityRepository = commodityRepository;
        this.priceRepository = priceRepository;
        this.runRepository = runRepository;
        this.eventPublisher = eventPublisher;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /** REST entry point: controllers stay off repository types (ArchUnit layering). */
    @FkAudit(action = "MANDI_MANUAL_SYNC")
    public MandiSyncRunResponse syncManually() {
        return syncNow(MandiIngestionRun.TriggerType.MANUAL);
    }

    public MandiSyncRunResponse syncNow(MandiIngestionRun.TriggerType trigger) {
        if (!props.hasApiKey()) {
            throw new BusinessException(503,
                    "Mandi price sync is not configured: set the DATA_GOV_IN_API_KEY environment variable "
                            + "(free key from https://data.gov.in).");
        }

        MandiIngestionRun run = new MandiIngestionRun();
        run.setSource(props.sourceName());
        run.setTriggerType(trigger);
        run.setStatus(MandiIngestionRun.Status.RUNNING);
        run = runRepository.save(run);

        Counters counters = new Counters();
        ReferenceCache cache = new ReferenceCache();
        try {
            int offset = 0;
            Integer total = null;
            for (int page = 0; page < props.maxPages(); page++) {
                DataGovMandiPage pageData = client.fetchPage(offset, props.pageSize());
                List<DataGovMandiRecord> records = pageData.records() == null ? List.of() : pageData.records();
                if (records.isEmpty()) {
                    break;
                }
                counters.fetched += records.size();
                transactionTemplate.executeWithoutResult(status -> processRecords(records, cache, counters));
                if (pageData.total() != null) {
                    total = pageData.total();
                }
                offset += records.size();
                if (total != null && offset >= total) {
                    break;
                }
                if (records.size() < props.pageSize()) {
                    break;
                }
            }
            run.setStatus(MandiIngestionRun.Status.SUCCESS);
        } catch (Exception e) {
            log.error("Mandi price sync failed after {} fetched records", counters.fetched, e);
            run.setStatus(counters.fetched > 0 ? MandiIngestionRun.Status.PARTIAL : MandiIngestionRun.Status.FAILED);
            run.setErrorMessage(abbreviate(e.getMessage()));
        }

        run.setFinishedAt(Instant.now(clock));
        run.setRecordsFetched(counters.fetched);
        run.setRecordsInserted(counters.inserted);
        run.setRecordsUpdated(counters.updated);
        run.setRecordsSkipped(counters.skipped);
        run.setRecordsRejected(counters.rejected);
        MandiIngestionRun finished = runRepository.save(run);

        if (counters.inserted + counters.updated > 0) {
            transactionTemplate.executeWithoutResult(status -> eventPublisher.publish(
                    FkTopics.PRICE_UPDATED, props.sourceName(),
                    new FkBaseEvent(FkTopics.PRICE_UPDATED, MarketPriceServiceConstants.SERVICE_ORIGIN)));
        }
        log.info("Mandi price sync {}: fetched={} inserted={} updated={} skipped={} rejected={}",
                finished.getStatus(), counters.fetched, counters.inserted, counters.updated,
                counters.skipped, counters.rejected);
        return toResponse(finished);
    }

    private void processRecords(List<DataGovMandiRecord> records, ReferenceCache cache, Counters counters) {
        for (DataGovMandiRecord record : records) {
            NormalizedRecord normalized = normalize(record);
            if (normalized == null) {
                counters.rejected++;
                continue;
            }
            MandiMarket market = cache.market(normalized, this::resolveMarket);
            Commodity commodity = cache.commodity(normalized.commodity(), this::resolveCommodity);
            upsert(normalized, market, commodity, counters);
        }
    }

    /**
     * Validation + normalization of one raw record. Returns {@code null} when
     * the record is unusable; the caller counts it as rejected. Values are
     * trimmed (the feed pads market names) but otherwise preserved as reported.
     */
    NormalizedRecord normalize(DataGovMandiRecord record) {
        String state = clean(record.state());
        String district = clean(record.district());
        String market = clean(record.market());
        String commodity = clean(record.commodity());
        if (state.isEmpty() || district.isEmpty() || market.isEmpty() || commodity.isEmpty()) {
            log.debug("Rejected mandi record with blank identity: {}", record);
            return null;
        }
        LocalDate arrivalDate = parseDate(record.arrivalDate());
        if (arrivalDate == null
                || arrivalDate.isBefore(OLDEST_PLAUSIBLE_DATE)
                || arrivalDate.isAfter(today().plusDays(1))) {
            log.debug("Rejected mandi record with invalid arrival date '{}'", record.arrivalDate());
            return null;
        }
        BigDecimal modal = parsePrice(record.modalPrice());
        if (modal == null) {
            // Missing price is missing data — never stored as zero.
            log.debug("Rejected mandi record without a usable modal price: {}", record);
            return null;
        }
        String variety = clean(record.variety());
        String grade = clean(record.grade());
        return new NormalizedRecord(state, district, market, commodity,
                variety.isEmpty() ? "Other" : variety,
                grade.isEmpty() ? "FAQ" : grade,
                arrivalDate, parsePrice(record.minPrice()), parsePrice(record.maxPrice()), modal);
    }

    private void upsert(NormalizedRecord record, MandiMarket market, Commodity commodity, Counters counters) {
        Optional<MandiPrice> existing = priceRepository
                .findByMarketIdAndCommodityIdAndVarietyAndGradeAndArrivalDate(
                        market.getId(), commodity.getId(), record.variety(), record.grade(), record.arrivalDate());
        if (existing.isEmpty()) {
            MandiPrice price = new MandiPrice();
            price.setMarket(market);
            price.setCommodity(commodity);
            price.setVariety(record.variety());
            price.setGrade(record.grade());
            price.setArrivalDate(record.arrivalDate());
            price.setMinPrice(record.minPrice());
            price.setMaxPrice(record.maxPrice());
            price.setModalPrice(record.modalPrice());
            price.setSource(props.sourceName());
            priceRepository.save(price);
            counters.inserted++;
            return;
        }

        MandiPrice current = existing.get();
        boolean withinCorrectionWindow = !record.arrivalDate()
                .isBefore(today().minusDays(props.correctionWindowDays()));
        boolean changed = !priceEquals(current.getMinPrice(), record.minPrice())
                || !priceEquals(current.getMaxPrice(), record.maxPrice())
                || !priceEquals(current.getModalPrice(), record.modalPrice());
        if (withinCorrectionWindow && changed) {
            current.setMinPrice(record.minPrice());
            current.setMaxPrice(record.maxPrice());
            current.setModalPrice(record.modalPrice());
            current.setSource(props.sourceName());
            priceRepository.save(current);
            counters.updated++;
        } else {
            // Duplicate of what we already hold, or a late edit outside the
            // correction window: history is never silently rewritten.
            counters.skipped++;
        }
    }

    private MandiMarket resolveMarket(NormalizedRecord record) {
        State state = stateRepository.findByStateNameIgnoreCase(record.state())
                .orElseGet(() -> {
                    State created = new State();
                    created.setStateName(record.state());
                    return stateRepository.save(created);
                });
        District district = districtRepository
                .findByStateIdAndDistrictNameIgnoreCase(state.getId(), record.district())
                .orElseGet(() -> {
                    District created = new District();
                    created.setState(state);
                    created.setDistrictName(record.district());
                    return districtRepository.save(created);
                });
        return marketRepository
                .findByDistrictIdAndMarketNameIgnoreCase(district.getId(), record.market())
                .orElseGet(() -> {
                    MandiMarket created = new MandiMarket();
                    created.setDistrict(district);
                    created.setMarketName(record.market());
                    return marketRepository.save(created);
                });
    }

    private Commodity resolveCommodity(String name) {
        return commodityRepository.findByCommodityNameIgnoreCase(name)
                .orElseGet(() -> {
                    Commodity created = new Commodity();
                    created.setCommodityName(name);
                    return commodityRepository.save(created);
                });
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }

    static String clean(String value) {
        return value == null ? "" : value.trim().replaceAll("\\s{2,}", " ");
    }

    static LocalDate parseDate(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        try {
            return LocalDate.parse(value, SOURCE_DATE);
        } catch (DateTimeParseException e) {
            try {
                return LocalDate.parse(value, ISO_DATE);
            } catch (DateTimeParseException ignored) {
                return null;
            }
        }
    }

    /** Positive prices only: blank, non-numeric or non-positive means "not reported" (NULL). */
    static BigDecimal parsePrice(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            BigDecimal value = new BigDecimal(raw.trim().replace(",", ""));
            return value.signum() > 0 ? value : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static boolean priceEquals(BigDecimal a, BigDecimal b) {
        if (a == null || b == null) {
            return a == null && b == null;
        }
        return a.compareTo(b) == 0;
    }

    private static String abbreviate(String message) {
        if (message == null) {
            return "Unknown error";
        }
        return message.length() <= 1000 ? message : message.substring(0, 997) + "...";
    }

    public static MandiSyncRunResponse toResponse(MandiIngestionRun run) {
        return new MandiSyncRunResponse(run.getId(), run.getSource(),
                run.getTriggerType() == null ? null : run.getTriggerType().name(),
                run.getStatus() == null ? null : run.getStatus().name(),
                run.getStartedAt(), run.getFinishedAt(),
                run.getRecordsFetched(), run.getRecordsInserted(), run.getRecordsUpdated(),
                run.getRecordsSkipped(), run.getRecordsRejected(), run.getErrorMessage());
    }

    record NormalizedRecord(String state, String district, String market, String commodity,
                            String variety, String grade, LocalDate arrivalDate,
                            BigDecimal minPrice, BigDecimal maxPrice, BigDecimal modalPrice) {}

    private static final class Counters {
        int fetched;
        int inserted;
        int updated;
        int skipped;
        int rejected;
    }

    /** Per-run cache so one sync does not re-query the same state/district/market/commodity thousands of times. */
    private static final class ReferenceCache {
        private final Map<String, MandiMarket> markets = new HashMap<>();
        private final Map<String, Commodity> commodities = new HashMap<>();

        MandiMarket market(NormalizedRecord record, Function<NormalizedRecord, MandiMarket> loader) {
            String key = (record.state() + "|" + record.district() + "|" + record.market())
                    .toLowerCase(Locale.ROOT);
            return markets.computeIfAbsent(key, k -> loader.apply(record));
        }

        Commodity commodity(String name, Function<String, Commodity> loader) {
            return commodities.computeIfAbsent(name.toLowerCase(Locale.ROOT), k -> loader.apply(name));
        }
    }
}

/**
 * Daily scheduled sync of the AGMARKNET feed. AGMARKNET publishes during the
 * morning, so the default cron (07:30 IST) catches the fresh day; both cron
 * and zone are configurable. The run is skipped — not failed — when ingestion
 * is disabled or no API key is configured.
 */
@org.springframework.stereotype.Component
class MandiPriceSyncScheduler {

    private static final Logger schedulerLog = LoggerFactory.getLogger(MandiPriceSyncScheduler.class);

    private final MandiPriceIngestionService ingestionService;
    private final MandiIngestionProperties props;

    MandiPriceSyncScheduler(MandiPriceIngestionService ingestionService,
                            MandiIngestionProperties props) {
        this.ingestionService = ingestionService;
        this.props = props;
    }

    @org.springframework.scheduling.annotation.Scheduled(
            cron = "${farmkart.mandi.ingestion.cron:0 30 7 * * *}",
            zone = "${farmkart.mandi.ingestion.zone:Asia/Kolkata}")
    public void dailySync() {
        if (!props.enabled()) {
            schedulerLog.debug("Mandi price sync disabled (farmkart.mandi.ingestion.enabled=false)");
            return;
        }
        if (!props.hasApiKey()) {
            schedulerLog.warn("Mandi price sync skipped: DATA_GOV_IN_API_KEY is not set "
                    + "(free key from https://data.gov.in)");
            return;
        }
        try {
            ingestionService.syncNow(MandiIngestionRun.TriggerType.SCHEDULED);
        } catch (Exception e) {
            // Already logged and recorded in mandi_ingestion_runs; never let the
            // scheduler thread die on a bad day.
            schedulerLog.error("Scheduled mandi price sync failed", e);
        }
    }
}
