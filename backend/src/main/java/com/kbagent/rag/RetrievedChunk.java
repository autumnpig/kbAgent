package com.kbagent.rag;

record RetrievedChunk(
        String chunkId,
        String documentId,
        String fileName,
        Integer pageNumber,
        int chunkIndex,
        String content,
        double score
) {
    Citation toCitation() {
        return new Citation("DOCUMENT", documentId, fileName, pageNumber, chunkId, chunkIndex, content, score);
    }
}
