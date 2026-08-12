package com.kbagent.document;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Comparator;
import java.util.List;

@Component
@ConditionalOnProperty(name = "kbagent.embedding.provider", havingValue = "openai")
public class OpenAiCompatibleEmbeddingClient implements EmbeddingClient {

    private final RestClient restClient;
    private final String model;
    private final int dimensions;

    public OpenAiCompatibleEmbeddingClient(
            RestClient.Builder builder,
            @Value("${kbagent.embedding.base-url}") String baseUrl,
            @Value("${kbagent.embedding.api-key}") String apiKey,
            @Value("${kbagent.embedding.model}") String model,
            @Value("${kbagent.embedding.dimensions}") int dimensions
    ) {
        RestClient.Builder configured = builder.baseUrl(baseUrl);
        if (apiKey != null && !apiKey.isBlank()) {
            configured.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey);
        }
        this.restClient = configured.build();
        this.model = model;
        this.dimensions = dimensions;
    }

    @Override
    public List<float[]> embed(List<String> texts) {
        EmbeddingResponse response = restClient.post()
                .uri("/embeddings")
                .body(new EmbeddingRequest(model, texts, dimensions))
                .retrieve()
                .body(EmbeddingResponse.class);
        if (response == null || response.data() == null || response.data().size() != texts.size()) {
            throw new IllegalStateException("Embedding 服务返回的数据数量不正确");
        }
        return response.data().stream()
                .sorted(Comparator.comparingInt(EmbeddingData::index))
                .map(data -> toArray(data.embedding()))
                .toList();
    }

    private float[] toArray(List<Double> values) {
        if (values.size() != dimensions) {
            throw new IllegalStateException("Embedding 维度与配置不一致");
        }
        float[] result = new float[values.size()];
        for (int index = 0; index < values.size(); index++) {
            result[index] = values.get(index).floatValue();
        }
        return result;
    }

    record EmbeddingRequest(String model, List<String> input, int dimensions) {
    }

    record EmbeddingResponse(List<EmbeddingData> data) {
    }

    record EmbeddingData(int index, List<Double> embedding) {
    }
}
