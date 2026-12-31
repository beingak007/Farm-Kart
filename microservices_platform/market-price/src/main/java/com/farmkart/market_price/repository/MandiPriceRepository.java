package com.farmkart.market_price.repository;

import com.farmkart.market_price.repository.entity.MandiPrice;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MandiPriceRepository extends JpaRepository<MandiPrice, Long>, JpaSpecificationExecutor<MandiPrice> {

    /** The daily uniqueness key — ingestion uses this for duplicate detection. */
    Optional<MandiPrice> findByMarketIdAndCommodityIdAndVarietyAndGradeAndArrivalDate(
            Long marketId, Long commodityId, String variety, String grade, LocalDate arrivalDate);

    @Query("SELECT MAX(p.arrivalDate) FROM MandiPrice p WHERE p.commodity.id = :commodityId")
    LocalDate findLatestArrivalDateForCommodity(@Param("commodityId") Long commodityId);

    @Query("SELECT MAX(p.arrivalDate) FROM MandiPrice p")
    LocalDate findLatestArrivalDate();

    @Override
    @EntityGraph(attributePaths = {"market", "market.district", "market.district.state", "commodity"})
    Page<MandiPrice> findAll(Specification<MandiPrice> spec, Pageable pageable);

    /** Latest reported row per (market, variety, grade) of a commodity inside one district. */
    @Query("""
            SELECT p FROM MandiPrice p
            JOIN FETCH p.market m JOIN FETCH m.district d JOIN FETCH d.state JOIN FETCH p.commodity
            WHERE d.id = :districtId AND p.commodity.id = :commodityId
              AND p.arrivalDate = (SELECT MAX(p2.arrivalDate) FROM MandiPrice p2
                                   WHERE p2.market = p.market AND p2.commodity = p.commodity
                                     AND p2.variety = p.variety AND p2.grade = p.grade)
            ORDER BY m.marketName ASC, p.variety ASC, p.grade ASC
            """)
    List<MandiPrice> findLatestPerMarket(@Param("districtId") Long districtId,
                                         @Param("commodityId") Long commodityId);

    @Query("""
            SELECT p FROM MandiPrice p
            JOIN FETCH p.market m JOIN FETCH m.district d JOIN FETCH d.state JOIN FETCH p.commodity
            WHERE d.id = :districtId AND p.commodity.id = :commodityId
              AND p.arrivalDate BETWEEN :fromDate AND :toDate
            ORDER BY p.arrivalDate ASC, m.marketName ASC, p.variety ASC
            """)
    List<MandiPrice> findHistory(@Param("districtId") Long districtId,
                                 @Param("commodityId") Long commodityId,
                                 @Param("fromDate") LocalDate fromDate,
                                 @Param("toDate") LocalDate toDate);

    /** One commodity across all districts that reported on the given arrival date. */
    @Query("""
            SELECT d.id AS districtId, d.districtName AS districtName, s.stateName AS stateName,
                   p.arrivalDate AS arrivalDate, COUNT(DISTINCT m.id) AS marketCount,
                   MIN(p.minPrice) AS minPrice, MAX(p.maxPrice) AS maxPrice,
                   AVG(p.modalPrice) AS avgModalPrice
            FROM MandiPrice p JOIN p.market m JOIN m.district d JOIN d.state s
            WHERE p.commodity.id = :commodityId AND p.arrivalDate = :arrivalDate
            GROUP BY d.id, d.districtName, s.stateName, p.arrivalDate
            ORDER BY AVG(p.modalPrice) DESC
            """)
    List<DistrictPriceSummaryView> summarizeDistrictWise(@Param("commodityId") Long commodityId,
                                                         @Param("arrivalDate") LocalDate arrivalDate);

    /**
     * Side-by-side comparison: for each requested district, aggregates the
     * commodity's prices on that district's own latest reported date (districts
     * do not all report every day).
     */
    @Query("""
            SELECT d.id AS districtId, d.districtName AS districtName, s.stateName AS stateName,
                   p.arrivalDate AS arrivalDate, COUNT(DISTINCT m.id) AS marketCount,
                   MIN(p.minPrice) AS minPrice, MAX(p.maxPrice) AS maxPrice,
                   AVG(p.modalPrice) AS avgModalPrice
            FROM MandiPrice p JOIN p.market m JOIN m.district d JOIN d.state s
            WHERE p.commodity.id = :commodityId AND d.id IN :districtIds
              AND p.arrivalDate = (SELECT MAX(p2.arrivalDate) FROM MandiPrice p2 JOIN p2.market m2
                                   WHERE m2.district = d AND p2.commodity.id = :commodityId)
            GROUP BY d.id, d.districtName, s.stateName, p.arrivalDate
            ORDER BY AVG(p.modalPrice) DESC
            """)
    List<DistrictPriceSummaryView> compareDistricts(@Param("commodityId") Long commodityId,
                                                    @Param("districtIds") Collection<Long> districtIds);

    /** Aggregated district-level view of one commodity's prices on one arrival date. */
    interface DistrictPriceSummaryView {

        Long getDistrictId();

        String getDistrictName();

        String getStateName();

        LocalDate getArrivalDate();

        Long getMarketCount();

        BigDecimal getMinPrice();

        BigDecimal getMaxPrice();

        Double getAvgModalPrice();
    }
}
