package com.gov.test.knowledge;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

@Component
class KnowledgeEmbeddings {
    static final int DIMENSIONS = 512;
    private static final int BATCH_SIZE = 10;

    private final URI endpoint;
    private final String model;
    private final String key;
    private final RestTemplate http;

    KnowledgeEmbeddings(@Value("${app.qwen.endpoint}") URI chatEndpoint,
                        @Value("${app.rag.embedding-endpoint}") String override,
                        @Value("${app.rag.embedding-model}") String model,
                        @Value("${app.qwen.api-key}") String key) {
        this.endpoint = override.isBlank() ? chatEndpoint.resolve("../embeddings") : URI.create(override);
        this.model = model;
        this.key = key;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3)).build());
        factory.setReadTimeout(Duration.ofSeconds(8));
        http = new RestTemplate(factory);
    }

    String version() {
        return model + ":" + DIMENSIONS;
    }

    boolean configured() {
        return !key.isBlank();
    }

    List<float[]> embed(List<String> texts) {
        var vectors = new ArrayList<float[]>(texts.size());
        for (int start = 0; start < texts.size(); start += BATCH_SIZE) {
            vectors.addAll(batch(texts.subList(start, Math.min(start + BATCH_SIZE, texts.size()))));
        }
        return vectors;
    }

    private List<float[]> batch(List<String> texts) {
        var headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(key);
        var request = Map.of("model", model, "input", texts, "dimensions", DIMENSIONS);
        JsonNode result = http.postForObject(endpoint, new HttpEntity<>(request, headers), JsonNode.class);
        JsonNode rows = result == null ? null : result.path("data");
        if (rows == null || !rows.isArray() || rows.size() != texts.size()) {
            throw new RestClientException("Embedding 服务返回数量不匹配");
        }
        var vectors = new float[texts.size()][];
        for (JsonNode row : rows) {
            int index = row.path("index").intValue();
            if (!row.path("index").isIntegralNumber() || index < 0 || index >= vectors.length || vectors[index] != null) {
                throw new RestClientException("Embedding 服务返回索引无效");
            }
            vectors[index] = normalize(row.path("embedding"));
        }
        return Arrays.asList(vectors);
    }

    private static float[] normalize(JsonNode input) {
        if (!input.isArray() || input.size() != DIMENSIONS) {
            throw new RestClientException("Embedding 服务返回维度不匹配");
        }
        float[] vector = new float[DIMENSIONS];
        double norm = 0;
        for (int i = 0; i < vector.length; i++) {
            vector[i] = (float) input.get(i).asDouble(Double.NaN);
            norm += (double) vector[i] * vector[i];
        }
        if (!Double.isFinite(norm) || norm == 0) {
            throw new RestClientException("Embedding 服务返回向量无效");
        }
        double length = Math.sqrt(norm);
        for (int i = 0; i < vector.length; i++) {
            vector[i] /= length;
        }
        return vector;
    }
}
