package com.kbagent.agent;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateAgentTaskRequest(
        @NotBlank String knowledgeBaseId,
        @NotNull JsonNode input,
        @Size(max = 100) String clientRequestId
) { }
