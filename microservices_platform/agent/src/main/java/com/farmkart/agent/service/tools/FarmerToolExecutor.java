package com.farmkart.agent.service.tools;

import com.farmkart.agent.service.llm.LlmClient.ToolDefinition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import com.farmkart.agent.service.http.FarmKartApiClient;

@Component
public class FarmerToolExecutor {

    @Value("${farmkart.services.farmer-url:http://localhost:8080/farm-kart}")
    private String farmerUrl;

    private final FarmKartApiClient rest;

    public FarmerToolExecutor(FarmKartApiClient rest) {
        this.rest = rest;
    }

    public ToolDefinition definition() {
        return new ToolDefinition(
            "get_farmer_profile",
            "Get a farmer's profile, farm details, and verification status by their user ID",
            """
            {
              "type": "object",
              "properties": {
                "userId": { "type": "integer", "description": "Farmer's platform user ID" }
              },
              "required": ["userId"]
            }
            """
        );
    }

    public String execute(String argsJson) {
        try {
            com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            long userId = mapper.readTree(argsJson).path("userId").asLong();
            String response = rest.get(farmerUrl + "/api/v1/farmers/user/" + userId);
            return response != null ? response : ToolResponseErrors.NO_DATA;
        } catch (Exception ex) {
            return ToolResponseErrors.SERVICE_UNAVAILABLE;
        }
    }
}
