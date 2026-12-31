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
import java.time.LocalDate;
import java.util.List;

/** Service contract; the implementation logic lives in MandiPriceQueryServiceImpl. */
public interface MandiPriceQueryService {

    List<StateResponse> listStates();

    List<DistrictResponse> listDistricts(Long stateId);

    List<MandiMarketResponse> listMarkets(Long districtId);

    List<CommodityResponse> listCommodities();

    PageResponse<MandiPriceResponse> search(String state, String district, String commodity, LocalDate date, int page, int size);

    List<DistrictPriceSummaryResponse> districtWise(String commodityName, LocalDate date);

    List<MandiPriceResponse> marketWise(String districtName, String stateName, String commodityName);

    List<MandiPriceResponse> history(String districtName, String stateName, String commodityName, LocalDate from, LocalDate to);

    List<DistrictPriceSummaryResponse> compare(String commodityName, List<Long> districtIds);

    MandiLastSyncResponse lastSync();

    List<MandiSyncRunResponse> listRecentRuns();
}
