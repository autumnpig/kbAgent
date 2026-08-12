package com.kbagent.document;

public record DocumentChunk(
        String id,
        String documentId,
        int processingVersion,
        int chunkIndex,
        Integer pageNumber,
        String content,
        int tokenCount
) {
}
