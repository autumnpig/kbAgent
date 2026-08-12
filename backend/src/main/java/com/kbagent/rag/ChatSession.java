package com.kbagent.rag;

import java.time.Instant;

public record ChatSession(
        String id,
        String knowledgeBaseId,
        String title,
        Instant createdAt,
        Instant updatedAt
) {
}
