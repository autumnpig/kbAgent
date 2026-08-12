package com.kbagent.rag;

import com.kbagent.document.EmbeddingClient;
import com.kbagent.document.MilvusSearchHit;
import com.kbagent.document.MilvusVectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class RagRetrievalService {

    private final EmbeddingClient embeddingClient;
    private final MilvusVectorStore vectorStore;
    private final RagRepository repository;
    private final int topK;

    public RagRetrievalService(
            EmbeddingClient embeddingClient,
            MilvusVectorStore vectorStore,
            RagRepository repository,
            @Value("${kbagent.rag.top-k:5}") int topK
    ) {
        this.embeddingClient = embeddingClient;
        this.vectorStore = vectorStore;
        this.repository = repository;
        this.topK = topK;
    }

    public List<RetrievedChunk> retrieve(String knowledgeBaseId, String question) {
        List<float[]> vectors = embeddingClient.embed(List.of(question));
        if (vectors.size() != 1) throw new IllegalStateException("查询向量服务返回的数据数量不正确");
        List<MilvusSearchHit> rawHits = vectorStore.search(knowledgeBaseId, vectors.getFirst(), topK * 3);
        List<VectorSearchHit> hits = rawHits.stream().map(hit -> new VectorSearchHit(hit.chunkId(), hit.score())).toList();
        return repository.resolveSearchHits(knowledgeBaseId, hits, topK);
    }
}
