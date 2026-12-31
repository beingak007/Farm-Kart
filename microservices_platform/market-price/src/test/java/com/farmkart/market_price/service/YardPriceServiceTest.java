package com.farmkart.market_price.service;

import com.farmkart.market_price.client.dto.YardPricePublishRequest;
import com.farmkart.market_price.client.dto.YardPriceResponse;
import com.farmkart.market_price.repository.YardPriceRepository;
import com.farmkart.market_price.repository.entity.YardPrice;
import com.farmkart.starter.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The yard price board (FARM-029): publishing replaces the previous active
 * price for the same yard+material; farmers browse by material, best price
 * first.
 */
class YardPriceServiceTest {

    private YardPriceRepository repo;
    private YardPriceService service;

    @BeforeEach
    void setUp() {
        repo = mock(YardPriceRepository.class);
        service = new YardPriceServiceImpl(repo);
        when(repo.save(any(YardPrice.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void publishingDeactivatesThePreviousActivePriceOfTheSameYardAndMaterial() {
        YardPrice previous = new YardPrice();
        previous.setYardName("Lasalgaon APMC");
        previous.setMaterialName("Onion");
        previous.setUnit("kg");
        previous.setPricePerUnit(new BigDecimal("20.00"));
        previous.setActive(true);
        when(repo.findByYardNameIgnoreCaseAndMaterialNameIgnoreCaseAndActiveTrue("Lasalgaon APMC", "Onion"))
                .thenReturn(List.of(previous));

        YardPriceResponse response = service.publish(77L, publish("22.50"));

        assertThat(previous.isActive()).isFalse();
        assertThat(response.pricePerUnit()).isEqualByComparingTo("22.50");
        assertThat(response.active()).isTrue();
    }

    @Test
    void publishingRequiresAuthentication() {
        assertThatThrownBy(() -> service.publish(null, publish("22.50")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Not authenticated");
        verify(repo, never()).save(any());
    }

    @Test
    void boardFiltersByMaterialBestPriceFirst() {
        Pageable page = PageRequest.of(0, 20);
        when(repo.findByMaterialNameIgnoreCaseAndActiveTrueOrderByPricePerUnitDesc(eq("Onion"), eq(page)))
                .thenReturn(new PageImpl<>(List.of()));

        service.board(" Onion ", null, page);

        verify(repo).findByMaterialNameIgnoreCaseAndActiveTrueOrderByPricePerUnitDesc("Onion", page);
    }

    @Test
    void boardWithoutFiltersListsAllActivePrices() {
        Pageable page = PageRequest.of(0, 20);
        when(repo.findByActiveTrueOrderByPublishedAtDesc(page)).thenReturn(new PageImpl<>(List.of()));

        service.board(null, "  ", page);

        verify(repo).findByActiveTrueOrderByPublishedAtDesc(page);
    }

    private static YardPricePublishRequest publish(String price) {
        return new YardPricePublishRequest(
                "Lasalgaon APMC", "Onion", "kg", new BigDecimal(price), "Grade A only");
    }
}
