package com.kbagent.document;

import java.time.Instant;

public record DocumentRecord(
        String id,
        String knowledgeBaseId,
        String fileName,
        String contentType,
        long fileSize,
        String objectKey,
        DocumentStatus status,
        int processingVersion,
        int progress,
        int chunkCount,
        String errorMessage,
        Instant createdAt,
        Instant updatedAt
) {
}
