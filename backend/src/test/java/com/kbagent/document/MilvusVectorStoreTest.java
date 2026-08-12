package com.kbagent.document;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.List;

import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class MilvusVectorStoreTest {

    @Test
    void createsVarcharPrimaryKeyWithRequiredMaxLength() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        MilvusVectorStore store = new MilvusVectorStore(
                builder,
                "http://milvus:19530",
                "",
                "chunks",
                3
        );

        server.expect(once(), requestTo("http://milvus:19530/v2/vectordb/collections/has"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"code\":0,\"data\":{\"has\":false}}", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://milvus:19530/v2/vectordb/collections/create"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("""
                        {
                          "collectionName": "chunks",
                          "dimension": 3,
                          "idType": "VarChar",
                          "primaryFieldName": "id",
                          "vectorFieldName": "vector",
                          "metricType": "COSINE",
                          "autoId": false,
                          "params": {"max_length": "64"}
                        }
                        """, true))
                .andRespond(withSuccess("{\"code\":0,\"data\":{}}", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://milvus:19530/v2/vectordb/entities/delete"))
                .andRespond(withSuccess("{\"code\":0,\"data\":{}}", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://milvus:19530/v2/vectordb/entities/insert"))
                .andRespond(withSuccess("{\"code\":0,\"data\":{}}", MediaType.APPLICATION_JSON));

        DocumentRecord document = new DocumentRecord(
                "document-1", "knowledge-base-1", "规范.docx", "application/docx", 10,
                "object-key", DocumentStatus.PROCESSING, 1, 75, 0, null, Instant.now(), Instant.now()
        );
        DocumentChunk chunk = new DocumentChunk("chunk-1", "document-1", 1, 0, null, "正文", 2);

        store.replaceDocument(document, List.of(chunk), List.of(new float[]{0.1f, 0.2f, 0.3f}));

        server.verify();
    }
}
