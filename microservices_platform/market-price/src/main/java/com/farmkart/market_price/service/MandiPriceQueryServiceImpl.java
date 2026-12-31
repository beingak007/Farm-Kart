package com.farmkart.market_price.service;

import com.farmkart.market_price.client.dto.CommodityResponse;
import com.farmkart.market_price.client.dto.DistrictPriceSummaryResponse;
import com.farmkart.market_price.client.dto.DistrictResponse;
import com.farmkart.market_price.client.dto.MandiLastSyncResponse;
import com.farmkart.market_price.client.dto.MandiMarketResponse;
import com.farmkart.market_price.client.dto.MandiPriceResponse;
import com.farmkart.market_price.client.dto.MandiSyncRunResponse;
import com.farmkart.market_price.client.dto.PageResponse;
import com.farmkart.market_price.client.dto.StateResponse;
import com.farmkart.market_price.repository.CommodityRepository;
import com.farmkart.market_price.repository.DistrictRepository;
import com.farmkart.market_price.repository.MandiIngestionRunRepository;
import com.farmkart.market_price.repository.MandiMarketRepository;
import com.farmkart.market_price.repository.MandiPriceRepository;
import com.farmkart.market_price.repository.StateRepository;
import com.farmkart.market_price.repository.entity.Commodity;
import com.farmkart.market_price.repository.entity.District;
import com.farmkart.market_price.repository.entity.MandiIngestionRun;
import com.farmkart.market_price.repository.entity.MandiPrice;
import com.farmkart.market_price.repository.MandiPriceRepository.DistrictPriceSummaryView;
import com.farmkart.starter.common.exception.BusinessException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Read side of the mandi price platform: reference data lookups, filtered
 * price search, district/market comparisons, history and data freshness.
 * All endpoints serve what the government source reported — aggregation is
 * the only derivation (per-district averages over reporting markets).
 */
@Service
public class MandiPriceQueryServiceImpl implements MandiPriceQueryService {

    /** More than a year of daily points per district serves nobody over REST. */
    private static final int MAX_HISTORY_DAYS = 400;
    private static final int MAX_COMPARE_DISTRICTS = 12;
    private static final int MAX_PAGE_SIZE = 100;

    private final StateRepository stateRepository;
    private final DistrictRepository districtRepository;
    private final MandiMarketRepository marketRepository;
    private final CommodityRepository commodityRepository;
    private final MandiPriceRepository priceRepository;
    private final MandiIngestionRunRepository runRepository;
    private final MandiIngestionProperties ingestionProperties;

    public MandiPriceQueryServiceImpl(StateRepository stateRepository,
                                  DistrictRepository districtRepository,
                                  MandiMarketRepository marketRepository,
                                  CommodityRepository commodityRepository,
                                  MandiPriceRepository priceRepository,
                                  MandiIngestionRunRepository runRepository,
                                  MandiIngestionProperties ingestionProperties) {
        this.stateRepository = stateRepository;
        this.districtRepository = districtRepository;
        this.marketRepository = marketRepository;
        this.commodityRepository = commodityRepository;
        this.priceRepository = priceRepository;
        this.runRepository = runRepository;
        this.ingestionProperties = ingestionProperties;
    }

    @Transactional(value = "appPostgresTransactionManager", readOnly = true)
    public List<StateResponse> listStates() {
        return stateRepository.findAllByOrderByStateNameAsc().stream()
                .map(s -> new StateResponse(s.getId(), s.getStateName(), s.getStateCode()))
                .toList();
    }

    @Transactional(value = "appPostgresTransactionManager", readOnly = true)
    public List<DistrictResponse> listDistricts(Long stateId) {
        return districtRepository.findByStateIdOrderByDistrictNameAsc(stateId).stream()
                .map(d -> new DistrictResponse(d.getId(), stateId, d.getDistrictName(), d.getDistrictCode()))
                .toList();
    }

    @Transactional(value = "appPostgresTransactionManager", readOnly = true)
    public List<MandiMarketResponse> listMarkets(Long districtId) {
        return marketRepository.findByDistrictIdOrderByMarketNameAsc(districtId).stream()
                .map(m -> new MandiMarketResponse(m.getId(), districtId, m.getMarketName(), m.getMarketCode()))
                .toList();
    }

    @Transactional(value = "appPostgresTransactionManager", readOnly = true)
    public List<CommodityResponse> listCommodities() {
        return commodityRepository.findAllByOrderByCommodityNameAsc().stream()
                .map(c -> new CommodityResponse(c.getId(), c.getCommodityName(), c.getCommodityCategory()))
                .toList();
    }

    /**
     * Filtered price browse: every filter optional, newest arrival dates first.
     * State/district match exactly (case-insensitive); commodity matches by
     * contains, so "onion" also finds "Onion(Red)".
     */
    @Transactional(value = "appPostgresTransactionManager", readOnly = true)
    public PageResponse<MandiPriceResponse> search(String state, String district, String commodity,
                                                   LocalDate date, int page, int size) {
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(Math.max(page, 0), pageSize,
                Sort.by(Sort.Order.desc("arrivalDate"), Sort.Order.asc("id")));

        List<Specification<MandiPrice>> filters = new ArrayList<>();
        if (notBlank(state)) {
            filters.add((root, query, cb) -> cb.equal(
                    cb.lower(root.get("market").get("district").get("state").get("stateName")),
                    state.trim().toLowerCase(Locale.ROOT)));
        }
        if (notBlank(district)) {
            filters.add((root, query, cb) -> cb.equal(
                    cb.lower(root.get("market").get("district").get("districtName")),
                    district.trim().toLowerCase(Locale.ROOT)));
        }
        if (notBlank(commodity)) {
            filters.add((root, query, cb) -> cb.like(
                    cb.lower(root.get("commodity").get("commodityName")),
                    "%" + commodity.trim().toLowerCase(Locale.ROOT) + "%"));
        }
        if (date != null) {
            filters.add((root, query, cb) -> cb.equal(root.get("arrivalDate"), date));
        }

        Page<MandiPrice> result = priceRepository.findAll(Specification.allOf(filters), pageable);
        return PageResponse.of(result.getContent().stream().map(this::toPriceResponse).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements());
    }

    /** One commodity across districts on one date (default: its latest reported date). */
    @Transactional(value = "appPostgresTransactionManager", readOnly = true)
    public List<DistrictPriceSummaryResponse> districtWise(String commodityName, LocalDate date) {
        Commodity commodity = requireCommodity(commodityName);
        LocalDate effectiveDate = date != null ? date
                : priceRepository.findLatestArrivalDateForCommodity(commodity.getId());
        if (effectiveDate == null) {
            return List.of();
        }
        return priceRepository.summarizeDistrictWise(commodity.getId(), effectiveDate).stream()
                .map(MandiPriceQueryServiceImpl::toSummaryResponse)
                .toList();
    }

    /** Latest reported price per market (and variety/grade) inside one district. */
    @Transactional(value = "appPostgresTransactionManager", readOnly = true)
    public List<MandiPriceResponse> marketWise(String districtName, String stateName, String commodityName) {
        District district = resolveDistrict(districtName, stateName);
        Commodity commodity = requireCommodity(commodityName);
        return priceRepository.findLatestPerMarket(district.getId(), commodity.getId()).stream()
                .map(this::toPriceResponse)
                .toList();
    }

    @Transactional(value = "appPostgresTransactionManager", readOnly = true)
    public List<MandiPriceResponse> history(String districtName, String stateName, String commodityName,
                                            LocalDate from, LocalDate to) {
        if (from.isAfter(to)) {
            throw new BusinessException(400, "'from' must be on or before 'to'.");
        }
        if (ChronoUnit.DAYS.between(from, to) > MAX_HISTORY_DAYS) {
            throw new BusinessException(400,
                    "History range is limited to " + MAX_HISTORY_DAYS + " days per request.");
        }
        District district = resolveDistrict(districtName, stateName);
        Commodity commodity = requireCommodity(commodityName);
        return priceRepository.findHistory(district.getId(), commodity.getId(), from, to).stream()
                .map(this::toPriceResponse)
                .toList();
    }

    /** Each district aggregated on its own latest reported date for the commodity. */
    @Transactional(value = "appPostgresTransactionManager", readOnly = true)
    public List<DistrictPriceSummaryResponse> compare(String commodityName, List<Long> districtIds) {
        if (districtIds == null || districtIds.isEmpty()) {
            throw new BusinessException(400, "Pass at least one district id to compare.");
        }
        if (districtIds.size() > MAX_COMPARE_DISTRICTS) {
            throw new BusinessException(400,
                    "At most " + MAX_COMPARE_DISTRICTS + " districts can be compared at once.");
        }
        Commodity commodity = requireCommodity(commodityName);
        return priceRepository.compareDistricts(commodity.getId(), districtIds).stream()
                .map(MandiPriceQueryServiceImpl::toSummaryResponse)
                .toList();
    }

    /** Data freshness for the dashboard footer: last good sync + newest arrival date held. */
    @Transactional(value = "appPostgresTransactionManager", readOnly = true)
    public MandiLastSyncResponse lastSync() {
        Optional<MandiIngestionRun> lastSuccess =
                runRepository.findTopByStatusOrderByFinishedAtDesc(MandiIngestionRun.Status.SUCCESS);
        return new MandiLastSyncResponse(
                lastSuccess.map(MandiIngestionRun::getFinishedAt).orElse(null),
                priceRepository.findLatestArrivalDate(),
                ingestionProperties.sourceName());
    }

    @Transactional(value = "appPostgresTransactionManager", readOnly = true)
    public List<MandiSyncRunResponse> listRecentRuns() {
        return runRepository.findTop20ByOrderByStartedAtDesc().stream()
                .map(MandiPriceIngestionServiceImpl::toResponse)
                .toList();
    }

    private Commodity requireCommodity(String name) {
        if (!notBlank(name)) {
            throw new BusinessException(400, "Query parameter 'commodity' is required.");
        }
        return commodityRepository.findByCommodityNameIgnoreCase(name.trim())
                .orElseThrow(() -> new BusinessException(404,
                        "Unknown commodity '" + name.trim() + "'. List /api/v1/commodities for valid names."));
    }

    private District resolveDistrict(String districtName, String stateName) {
        if (!notBlank(districtName)) {
            throw new BusinessException(400, "Query parameter 'district' is required.");
        }
        String district = districtName.trim();
        if (notBlank(stateName)) {
            Long stateId = stateRepository.findByStateNameIgnoreCase(stateName.trim())
                    .orElseThrow(() -> new BusinessException(404,
                            "Unknown state '" + stateName.trim() + "'."))
                    .getId();
            return districtRepository.findByStateIdAndDistrictNameIgnoreCase(stateId, district)
                    .orElseThrow(() -> new BusinessException(404,
                            "Unknown district '" + district + "' in state '" + stateName.trim() + "'."));
        }
        List<District> matches = districtRepository.findByDistrictNameIgnoreCase(district);
        if (matches.isEmpty()) {
            throw new BusinessException(404, "Unknown district '" + district + "'.");
        }
        if (matches.size() > 1) {
            throw new BusinessException(400,
                    "District '" + district + "' exists in more than one state — pass the 'state' parameter too.");
        }
        return matches.get(0);
    }

    private MandiPriceResponse toPriceResponse(MandiPrice price) {
        return new MandiPriceResponse(
                price.getId(),
                price.getMarket().getDistrict().getState().getStateName(),
                price.getMarket().getDistrict().getDistrictName(),
                price.getMarket().getMarketName(),
                price.getCommodity().getCommodityName(),
                price.getVariety(),
                price.getGrade(),
                price.getArrivalDate(),
                price.getMinPrice(),
                price.getMaxPrice(),
                price.getModalPrice(),
                MandiPriceResponse.UNIT_INR_PER_QUINTAL,
                price.getSource(),
                price.getUpdatedAt());
    }

    private static DistrictPriceSummaryResponse toSummaryResponse(DistrictPriceSummaryView view) {
        BigDecimal avg = view.getAvgModalPrice() == null ? null
                : BigDecimal.valueOf(view.getAvgModalPrice()).setScale(2, RoundingMode.HALF_UP);
        return new DistrictPriceSummaryResponse(view.getDistrictId(), view.getDistrictName(),
                view.getStateName(), view.getArrivalDate(),
                view.getMarketCount() == null ? 0 : view.getMarketCount(),
                view.getMinPrice(), view.getMaxPrice(), avg);
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
