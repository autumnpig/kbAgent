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
import com.kbagent.rag.RetrievedChunk;

@Component
public class MilvusVectorStore {

    private final RestClient restClient;
    private final String collectionName;
    private final String sparseCollectionName;
    private final int dimensions;
    private volatile boolean collectionReady;
    private volatile boolean sparseCollectionReady;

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
        this.sparseCollectionName = collectionName + "_bm25";
        this.dimensions = dimensions;
    }

    public void replaceDocument(DocumentRecord document, List<DocumentChunk> chunks, List<float[]> vectors) {
        if (chunks.size() != vectors.size()) {
            throw new IllegalArgumentException("Chunk 与向量数量不一致");
        }
        ensureCollection();
        ensureSparseCollection();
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
        for (int offset = 0; offset < chunks.size(); offset += 100) {
            int end = Math.min(chunks.size(), offset + 100);
            List<Map<String, Object>> data = new ArrayList<>(end - offset);
            for (int index = offset; index < end; index++) {
                DocumentChunk chunk = chunks.get(index);
                data.add(Map.of(
                        "id", chunk.id(),
                        "content", lexicalize(chunk.content()),
                        "knowledge_base_id", document.knowledgeBaseId(),
                        "document_id", document.id()
                ));
            }
            post("/v2/vectordb/entities/insert", Map.of("collectionName", sparseCollectionName, "data", data));
        }
    }

    public void deleteByDocument(String documentId) {
        if (collectionReady || collectionExists(collectionName)) {
            collectionReady = true;
            deleteFrom(collectionName, documentId);
        }
        if (sparseCollectionReady || collectionExists(sparseCollectionName)) {
            sparseCollectionReady = true;
            deleteFrom(sparseCollectionName, documentId);
        }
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

    public List<MilvusSearchHit> searchSparse(String knowledgeBaseId, String query, int limit) {
        ensureSparseCollection();
        JsonNode response = post("/v2/vectordb/entities/search", Map.of(
                "collectionName", sparseCollectionName,
                "data", List.of(lexicalize(query)),
                "annsField", "sparse",
                "filter", "knowledge_base_id == \"" + escapeFilterValue(knowledgeBaseId) + "\"",
                "limit", limit,
                "outputFields", List.of("id")
        ));
        JsonNode data = response.path("data");
        if (!data.isArray()) throw new IllegalStateException("Milvus Sparse 检索返回的数据格式不正确");
        List<MilvusSearchHit> hits = new ArrayList<>();
        for (JsonNode item : data) {
            String id=item.path("id").asText();
            if(!id.isBlank())hits.add(new MilvusSearchHit(id,item.path("distance").asDouble(item.path("score").asDouble())));
        }
        return hits;
    }

    public void upsertSparse(String knowledgeBaseId,List<RetrievedChunk> chunks){ensureSparseCollection();for(int offset=0;offset<chunks.size();offset+=100){int end=Math.min(chunks.size(),offset+100);List<Map<String,Object>> data=new ArrayList<>(end-offset);for(int i=offset;i<end;i++){RetrievedChunk c=chunks.get(i);data.add(Map.of("id",c.chunkId(),"content",lexicalize(c.content()),"knowledge_base_id",knowledgeBaseId,"document_id",c.documentId()));}post("/v2/vectordb/entities/upsert",Map.of("collectionName",sparseCollectionName,"data",data));}}

    private synchronized void ensureCollection() {
        if (collectionReady) {
            return;
        }
        if (!collectionExists(collectionName)) {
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

    private synchronized void ensureSparseCollection() {
        if(sparseCollectionReady)return;
        if(!collectionExists(sparseCollectionName)) {
            post("/v2/vectordb/collections/create", Map.of(
                    "collectionName", sparseCollectionName,
                    "schema", Map.of(
                            "autoId", false,
                            "enabledDynamicField", false,
                            "fields", List.of(
                                    Map.of("fieldName","id","dataType","VarChar","isPrimary",true,"elementTypeParams",Map.of("max_length",64)),
                                    Map.of("fieldName","content","dataType","VarChar","elementTypeParams",Map.of("max_length",65535,"enable_analyzer",true)),
                                    Map.of("fieldName","knowledge_base_id","dataType","VarChar","elementTypeParams",Map.of("max_length",64)),
                                    Map.of("fieldName","document_id","dataType","VarChar","elementTypeParams",Map.of("max_length",64)),
                                    Map.of("fieldName","sparse","dataType","SparseFloatVector")
                            ),
                            "functions", List.of(Map.of("name","content_bm25","type","BM25","inputFieldNames",List.of("content"),"outputFieldNames",List.of("sparse"),"params",Map.of()))
                    ),
                    "indexParams", List.of(Map.of("fieldName","sparse","indexName","sparse","metricType","BM25","params",Map.of("index_type","SPARSE_INVERTED_INDEX","inverted_index_algo","DAAT_MAXSCORE")))
            ));
        }
        sparseCollectionReady=true;
    }

    private boolean collectionExists(String name) {
        JsonNode response = post("/v2/vectordb/collections/has", Map.of("collectionName", name));
        return response.path("data").path("has").asBoolean(false);
    }

    private void deleteFrom(String name,String documentId){post("/v2/vectordb/entities/delete",Map.of("collectionName",name,"filter","document_id == \""+escapeFilterValue(documentId)+"\""));}

    public static String lexicalize(String text){String normalized=text.toLowerCase(java.util.Locale.ROOT);java.util.regex.Matcher matcher=java.util.regex.Pattern.compile("[a-z]+[a-z0-9._-]*|[0-9]+(?:\\.[0-9]+)?|[\\p{IsHan}]").matcher(normalized);List<String> tokens=new ArrayList<>();while(matcher.find())tokens.add(matcher.group());return String.join(" ",tokens);}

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
