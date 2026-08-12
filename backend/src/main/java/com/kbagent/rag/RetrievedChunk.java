package com.kbagent.rag;

public record RetrievedChunk(
        String chunkId,
        String documentId,
        String fileName,
        Integer pageNumber,
        int chunkIndex,
        String content,
        double score
) {
    public Citation toCitation() {
        return new Citation("DOCUMENT", documentId, fileName, pageNumber, chunkId, chunkIndex, content, score);
    }
}
