package com.kbagent.document;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class MilvusVectorStore {

    private final RestClient restClient;
    private final String collectionName;
    private final int dimensions;
    private volatile boolean collectionReady;

    public MilvusVectorStore(
            RestClient.Builder builder,
            @Value("${kbagent.vector.milvus-endpoint}") String endpoint,
            @Value("${kbagent.vector.milvus-token}") String token,
            @Value("${kbagent.vector.collection-name}") String collectionName,
            @Value("${kbagent.embedding.dimensions}") int dimensions
    ) {
        RestClient.Builder configured = builder.baseUrl(endpoint);
        if (token != null && !token.isBlank()) {
            configured.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        this.restClient = configured.build();
        this.collectionName = collectionName;
        this.dimensions = dimensions;
    }

    public void replaceDocument(DocumentRecord document, List<DocumentChunk> chunks, List<float[]> vectors) {
        if (chunks.size() != vectors.size()) {
            throw new IllegalArgumentException("Chunk 与向量数量不一致");
        }
        ensureCollection();
        deleteByDocument(document.id());
        for (int offset = 0; offset < chunks.size(); offset += 100) {
            int end = Math.min(chunks.size(), offset + 100);
            List<Map<String, Object>> data = new ArrayList<>(end - offset);
            for (int index = offset; index < end; index++) {
                DocumentChunk chunk = chunks.get(index);
                Map<String, Object> entity = new LinkedHashMap<>();
                entity.put("id", chunk.id());
                entity.put("vector", vectors.get(index));
                entity.put("knowledge_base_id", document.knowledgeBaseId());
                entity.put("document_id", document.id());
                entity.put("processing_version", chunk.processingVersion());
                entity.put("chunk_index", chunk.chunkIndex());
                entity.put("file_name", document.fileName());
                entity.put("content", chunk.content());
                if (chunk.pageNumber() != null) {
                    entity.put("page_number", chunk.pageNumber());
                }
                data.add(entity);
            }
            post("/v2/vectordb/entities/insert", Map.of(
                    "collectionName", collectionName,
                    "data", data
            ));
        }
    }

    public void deleteByDocument(String documentId) {
        if (!collectionReady && !collectionExists()) {
            return;
        }
        collectionReady = true;
        post("/v2/vectordb/entities/delete", Map.of(
                "collectionName", collectionName,
                "filter", "document_id == \"" + documentId + "\""
        ));
    }

    public List<MilvusSearchHit> search(String knowledgeBaseId, float[] vector, int limit) {
        ensureCollection();
        JsonNode response = post("/v2/vectordb/entities/search", Map.of(
                "collectionName", collectionName,
                "data", List.of(vector),
                "annsField", "vector",
                "filter", "knowledge_base_id == \"" + escapeFilterValue(knowledgeBaseId) + "\"",
                "limit", limit,
                "outputFields", List.of("id")
        ));
        JsonNode data = response.path("data");
        if (!data.isArray()) {
            throw new IllegalStateException("Milvus 检索返回的数据格式不正确");
        }
        List<MilvusSearchHit> hits = new ArrayList<>();
        for (JsonNode item : data) {
            String id = item.path("id").asText();
            if (!id.isBlank()) {
                hits.add(new MilvusSearchHit(id, item.path("distance").asDouble(item.path("score").asDouble())));
            }
        }
        return hits;
    }

    private synchronized void ensureCollection() {
        if (collectionReady) {
            return;
        }
        if (!collectionExists()) {
            post("/v2/vectordb/collections/create", Map.of(
                    "collectionName", collectionName,
                    "dimension", dimensions,
                    "metricType", "COSINE",
                    "idType", "VarChar",
                    "primaryFieldName", "id",
                    "vectorFieldName", "vector",
                    "autoId", false,
                    "params", Map.of("max_length", "64")
            ));
        }
        collectionReady = true;
    }

    private boolean collectionExists() {
        JsonNode response = post("/v2/vectordb/collections/has", Map.of("collectionName", collectionName));
        return response.path("data").path("has").asBoolean(false);
    }

    private JsonNode post(String path, Object body) {
        JsonNode response = restClient.post()
                .uri(path)
                .body(body)
                .retrieve()
                .body(JsonNode.class);
        if (response == null) {
            throw new IllegalStateException("Milvus 返回空响应");
        }
        int code = response.path("code").asInt(-1);
        if (code != 0) {
            throw new IllegalStateException("Milvus 操作失败: " + response.path("message").asText("unknown error"));
        }
        return response;
    }

    private String escapeFilterValue(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
