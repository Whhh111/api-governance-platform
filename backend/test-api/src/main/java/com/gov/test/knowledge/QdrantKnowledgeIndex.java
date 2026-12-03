package com.gov.test.knowledge;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
class QdrantKnowledgeIndex {
    private final String collection;
    private final String url;
    private final HttpHeaders headers;
    private final RestTemplate http;
    private volatile boolean ready;

    QdrantKnowledgeIndex(@Value("${app.rag.qdrant-url}") String origin,
                         @Value("${app.rag.qdrant-collection}") String collection,
                         @Value("${app.rag.qdrant-api-key}") String apiKey) {
        if (!collection.matches("[A-Za-z0-9_-]{1,64}")) throw new IllegalArgumentException("无效的 Qdrant 集合名");
        this.collection = collection;
        this.url = origin.replaceAll("/+$", "") + "/collections/" + collection;
        headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (!apiKey.isBlank()) headers.set("api-key", apiKey);
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(4));
        http = new RestTemplate(factory);
    }

    String version(String embeddingVersion) {
        return collection + ":" + embeddingVersion;
    }

    boolean isReady() {
        return ready;
    }

    boolean ensureCollection() {
        try {
            JsonNode info;
            try {
                info = call(HttpMethod.GET, "", null).path("result");
            } catch (HttpClientErrorException.NotFound ex) {
                try {
                    call(HttpMethod.PUT, "", Map.of("vectors",
                            Map.of("size", KnowledgeEmbeddings.DIMENSIONS, "distance", "Cosine")));
                } catch (HttpClientErrorException.Conflict ignored) {
                    // Another indexer created the collection after our GET.
                }
                info = call(HttpMethod.GET, "", null).path("result");
            }
            JsonNode config = info.path("config").path("params").path("vectors");
            if (config.path("size").asInt() != KnowledgeEmbeddings.DIMENSIONS
                    || !"Cosine".equalsIgnoreCase(config.path("distance").asText())) {
                throw new RestClientException("Qdrant 集合维度或距离函数不匹配");
            }
            ready = true;
            return info.path("points_count").asLong(-1) == 0;
        } catch (RestClientException ex) {
            ready = false;
            throw ex;
        }
    }

    void upsert(long id, int revision, String version, List<String> segments, List<float[]> vectors) {
        var points = new ArrayList<Map<String, Object>>(segments.size());
        for (int i = 0; i < segments.size(); i++) {
            String stableId = UUID.nameUUIDFromBytes((version + "/" + id + "/" + revision + "/" + i)
                    .getBytes(StandardCharsets.UTF_8)).toString();
            points.add(Map.of("id", stableId, "vector", vectors.get(i), "payload", Map.of(
                    "article_id", id, "revision", revision, "version", version, "text", segments.get(i))));
        }
        call(HttpMethod.PUT, "/points?wait=true", Map.of("points", points));
    }

    void deleteThrough(long id, int revision) {
        call(HttpMethod.POST, "/points/delete?wait=true", Map.of("filter", Map.of("must", List.of(
                match("article_id", id), Map.of("key", "revision", "range", Map.of("lte", revision))))));
    }

    List<Candidate> search(float[] query, String version) {
        try {
            JsonNode points = call(HttpMethod.POST, "/points/query", Map.of(
                    "query", query, "limit", 24, "score_threshold", 0.45, "with_payload", true,
                    "filter", Map.of("must", List.of(match("version", version)))))
                    .path("result").path("points");
            if (!points.isArray()) throw new RestClientException("Qdrant 查询响应格式无效");
            var result = new ArrayList<Candidate>(points.size());
            for (JsonNode point : points) {
                JsonNode payload = point.path("payload");
                result.add(new Candidate(payload.path("article_id").asLong(), payload.path("revision").asInt(),
                        payload.path("text").asText()));
            }
            return result;
        } catch (RestClientException ex) {
            ready = false;
            throw ex;
        }
    }

    private static Map<String, Object> match(String key, Object value) {
        return Map.of("key", key, "match", Map.of("value", value));
    }

    private JsonNode call(HttpMethod method, String path, Object body) {
        JsonNode response = http.exchange(url + path, method, new HttpEntity<>(body, headers), JsonNode.class).getBody();
        if (response == null || !"ok".equals(response.path("status").asText())) {
            throw new RestClientException("Qdrant 返回无效响应");
        }
        return response;
    }

    record Candidate(long id, int revision, String text) {}
}
