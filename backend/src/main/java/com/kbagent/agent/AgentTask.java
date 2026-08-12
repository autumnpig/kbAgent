package com.kbagent.agent;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;

public record AgentTask(
        String id, String ownerId, String agentType, String knowledgeBaseId,
        JsonNode input, AgentTaskStatus status, int progress, String stage,
        int runVersion, String model, String promptVersion, String knowledgeBaseVersion,
        String resultFileName, String errorMessage, String retryOfTaskId,
        Instant createdAt, Instant startedAt, Instant completedAt, Instant updatedAt
) { }
