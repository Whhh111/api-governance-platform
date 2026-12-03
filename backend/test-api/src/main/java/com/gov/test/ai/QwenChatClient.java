package com.gov.test.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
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

@Component
public class QwenChatClient {
    private final ObjectMapper json;
    private final URI endpoint;
    private final String model;
    private final String apiKey;
    private final RestTemplate http;

    QwenChatClient(ObjectMapper json, @Value("${app.qwen.endpoint}") URI endpoint,
                   @Value("${app.qwen.model}") String model, @Value("${app.qwen.api-key}") String apiKey) {
        this.json = json;
        this.endpoint = endpoint;
        this.model = model;
        this.apiKey = apiKey;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(4)).build());
        factory.setReadTimeout(Duration.ofSeconds(16));
        http = new RestTemplate(factory);
    }

    public boolean configured() {
        return !apiKey.isBlank();
    }

    public JsonNode complete(ArrayNode messages, ArrayNode tools, boolean allowTools, int maxTokens) {
        return completeWithUsage(messages, tools, allowTools, maxTokens).message();
    }

    public Completion completeWithUsage(ArrayNode messages, ArrayNode tools, boolean allowTools, int maxTokens) {
        if (!configured()) throw new IllegalStateException("商城尚未配置 Qwen 服务");
        ObjectNode request = json.createObjectNode().put("model", model).put("max_tokens", maxTokens)
                .put("enable_thinking", false);
        request.set("messages", messages);
        if (!tools.isEmpty()) {
            request.set("tools", tools);
            request.put("tool_choice", allowTools ? "auto" : "none");
        }
        var headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(apiKey);
        try {
            JsonNode response = http.postForObject(endpoint, new HttpEntity<>(request, headers), JsonNode.class);
            if (response == null) return new Completion(json.missingNode(), null);
            JsonNode usage = response.path("usage");
            Usage tokens = usage.path("prompt_tokens").isIntegralNumber() && usage.path("completion_tokens").isIntegralNumber()
                    ? new Usage(usage.path("prompt_tokens").asLong(), usage.path("completion_tokens").asLong(),
                    usage.path("prompt_tokens_details").path("cached_tokens").asLong())
                    : null;
            return new Completion(response.path("choices").path(0).path("message"), tokens);
        } catch (RestClientException e) {
            throw new RestClientException("Qwen 服务暂不可用，请稍后重试");
        }
    }

    public record Completion(JsonNode message, Usage usage) {}

    public record Usage(long promptTokens, long completionTokens, long cachedTokens) {}
}
