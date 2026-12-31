package com.farmkart.agent.service;

import com.farmkart.agent.client.dto.AgentChatRequest;
import com.farmkart.agent.client.dto.AgentChatResponse;

/** Service contract; the implementation logic lives in AgentServiceImpl. */
public interface AgentService {

    AgentChatResponse chat(AgentChatRequest req);
}
