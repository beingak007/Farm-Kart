package com.farmkart.market_price.service.ingestion;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The exact envelope and field shapes served by api.data.gov.in resource
 * 9ef84268-d588-465a-a308-a864a43d0070 (verified live): prices arrive as JSON
 * numbers, limit as a string, plus plenty of metadata fields we ignore.
 */
class DataGovMandiPageMappingTest {

    private static final String LIVE_SHAPE = """
            {
              "index_name": "9ef84268-d588-465a-a308-a864a43d0070",
              "title": "Current Daily Price of Various Commodities from Various Markets (Mandi)",
              "total": 6715,
              "count": 2,
              "limit": "2",
              "offset": "0",
              "records": [
                {
                  "state": "Maharashtra",
                  "district": "Ratnagiri",
                  "market": "APMC Ratnagiri (Nachane) ",
                  "commodity": "Bhindi(Ladies Finger)",
                  "variety": "Other",
                  "grade": "Local",
                  "arrival_date": "31/12/2026",
                  "min_price": 6000,
                  "max_price": 7000,
                  "modal_price": 6500
                },
                {
                  "state": "Maharashtra",
                  "district": "Ratnagiri",
                  "market": "APMC Ratnagiri (Nachane) ",
                  "commodity": "Tomato",
                  "variety": "Other",
                  "grade": "Local",
                  "arrival_date": "31/12/2026",
                  "min_price": 1200,
                  "max_price": 1600,
                  "modal_price": 1400
                }
              ]
            }
            """;

    @Test
    void mapsTheLiveApiShape() throws Exception {
        DataGovMandiPage page = new ObjectMapper().readValue(LIVE_SHAPE, DataGovMandiPage.class);

        assertThat(page.total()).isEqualTo(6715);
        assertThat(page.count()).isEqualTo(2);
        assertThat(page.records()).hasSize(2);
        DataGovMandiRecord first = page.records().get(0);
        assertThat(first.state()).isEqualTo("Maharashtra");
        assertThat(first.market()).isEqualTo("APMC Ratnagiri (Nachane) ");
        assertThat(first.arrivalDate()).isEqualTo("31/12/2026");
        // Numeric JSON prices land as strings for defensive parsing.
        assertThat(first.minPrice()).isEqualTo("6000");
        assertThat(first.modalPrice()).isEqualTo("6500");
    }
}
