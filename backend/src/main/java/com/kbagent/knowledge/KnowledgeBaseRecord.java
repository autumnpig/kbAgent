package com.kbagent.knowledge;

import java.time.Instant;

public record KnowledgeBaseRecord(
        String id,
        String name,
        String description,
        Instant createdAt,
        Instant updatedAt
) {
}
