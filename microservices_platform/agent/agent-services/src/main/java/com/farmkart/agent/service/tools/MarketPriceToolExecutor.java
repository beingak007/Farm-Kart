package com.farmkart.agent.service.tools;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.farmkart.agent.service.llm.LlmClient.ToolDefinition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import com.farmkart.agent.service.http.FarmKartApiClient;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Component
public class MarketPriceToolExecutor {

    @Value("${farmkart.services.market-price-url:http://localhost:8080/farm-kart}")
    private String marketPriceUrl;

    private final FarmKartApiClient rest;
    private final ObjectMapper mapper = new ObjectMapper();

    public MarketPriceToolExecutor(FarmKartApiClient rest) {
        this.rest = rest;
    }

    public ToolDefinition definition() {
        return new ToolDefinition(
            "get_mandi_prices",
            "Get the latest mandi (wholesale market) prices for a crop in an Indian state",
            """
            {
              "type": "object",
              "properties": {
                "cropName": { "type": "string", "description": "Crop name, e.g. wheat, onion, tomato" },
                "state":    { "type": "string", "description": "Indian state, e.g. Maharashtra, Punjab" }
              },
              "required": ["cropName", "state"]
            }
            """
        );
    }

    public String execute(String argsJson) {
        try {
            var node     = mapper.readTree(argsJson);
            String crop  = node.path("cropName").asText();
            String state = node.path("state").asText();
            // FARM-031: mandi prices moved to the normalized /mandi-prices API
            // (public read). Commodity matches by contains, newest dates first.
            String url   = marketPriceUrl + "/api/v1/mandi-prices?commodity="
                    + URLEncoder.encode(crop, StandardCharsets.UTF_8)
                    + "&state=" + URLEncoder.encode(state, StandardCharsets.UTF_8)
                    + "&size=20";
            String response = rest.get(url);
            return response != null ? response : ToolResponseErrors.NO_DATA;
        } catch (Exception ex) {
            return ToolResponseErrors.SERVICE_UNAVAILABLE;
        }
    }
}
