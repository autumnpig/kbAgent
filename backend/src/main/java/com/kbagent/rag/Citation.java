package com.kbagent.rag;

public record Citation(
        String sourceType,
        String documentId,
        String fileName,
        Integer pageNumber,
        String chunkId,
        int chunkIndex,
        String quote,
        double score
) {
}
