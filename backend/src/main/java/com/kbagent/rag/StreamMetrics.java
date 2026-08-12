package com.kbagent.rag;

public record StreamMetrics(
        int promptTokens,
        int completionTokens,
        int totalTokens,
        long totalDurationMs,
        Long firstTokenDurationMs,
        int modelAttempts
) {
}
