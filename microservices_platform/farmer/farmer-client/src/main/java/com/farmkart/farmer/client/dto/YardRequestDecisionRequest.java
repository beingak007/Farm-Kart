package com.farmkart.farmer.client.dto;

import jakarta.validation.constraints.Size;

/** Yard's optional note accompanying an accept/reject decision. */
public record YardRequestDecisionRequest(
        @Size(max = 500) String note
) {}
