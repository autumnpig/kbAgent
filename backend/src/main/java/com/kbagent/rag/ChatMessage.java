package com.kbagent.rag;

import java.time.Instant;
import java.util.List;

public record ChatMessage(
        String id,
        String sessionId,
        ChatRole role,
        String content,
        MessageStatus status,
        boolean refused,
        String model,
        Instant createdAt,
        List<Citation> citations,
        StreamMetrics metrics
) {
}
