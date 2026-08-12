package com.kbagent.document;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;

@Component
@ConditionalOnProperty(name = "kbagent.embedding.provider", havingValue = "local", matchIfMissing = true)
public class LocalHashEmbeddingClient implements EmbeddingClient {

    private final int dimensions;

    public LocalHashEmbeddingClient(@Value("${kbagent.embedding.dimensions}") int dimensions) {
        if (dimensions < 8) {
            throw new IllegalArgumentException("Embedding dimensions must be at least 8");
        }
        this.dimensions = dimensions;
    }

    @Override
    public List<float[]> embed(List<String> texts) {
        List<float[]> result = new ArrayList<>(texts.size());
        for (String text : texts) {
            result.add(embedOne(text));
        }
        return result;
    }

    private float[] embedOne(String text) {
        float[] vector = new float[dimensions];
        int[] codePoints = text.codePoints().toArray();
        if (codePoints.length == 0) {
            return vector;
        }
        for (int index = 0; index < codePoints.length; index++) {
            int end = Math.min(codePoints.length, index + 3);
            String gram = new String(codePoints, index, end - index);
            byte[] hash = sha256(gram);
            int bucket = ((hash[0] & 0xff) << 8 | (hash[1] & 0xff)) % dimensions;
            vector[bucket] += (hash[2] & 1) == 0 ? 1.0f : -1.0f;
        }
        normalize(vector);
        return vector;
    }

    private byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private void normalize(float[] vector) {
        double sum = 0;
        for (float value : vector) {
            sum += value * value;
        }
        if (sum == 0) {
            return;
        }
        double norm = Math.sqrt(sum);
        for (int index = 0; index < vector.length; index++) {
            vector[index] = (float) (vector[index] / norm);
        }
    }
}
