package com.gov.test.report;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
@ConditionalOnProperty(name = "app.sales-report.enabled", havingValue = "true")
class FeishuSalesWebhook {
    private final URI endpoint;
    private final String secret;
    private final RestTemplate http;

    FeishuSalesWebhook(@Value("${app.sales-report.webhook}") String webhook,
                      @Value("${app.sales-report.secret}") String secret) {
        endpoint = parseEndpoint(webhook);
        this.secret = secret;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3)).build());
        factory.setReadTimeout(Duration.ofSeconds(8));
        http = new RestTemplate(factory);
    }

    Outcome send(String text) {
        var message = new LinkedHashMap<String, Object>();
        message.put("msg_type", "text");
        message.put("content", Map.of("text", text));
        if (!secret.isBlank()) {
            String timestamp = Long.toString(Instant.now().getEpochSecond());
            message.put("timestamp", timestamp);
            message.put("sign", sign(timestamp));
        }
        var headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        try {
            var response = http.postForEntity(endpoint, new HttpEntity<>(message, headers), JsonNode.class);
            if (!response.getStatusCode().is2xxSuccessful()) {
                return new Outcome("UNKNOWN", "HTTP " + response.getStatusCode().value());
            }
            JsonNode body = response.getBody();
            if (body != null) {
                JsonNode code = body.has("code") ? body.get("code") : body.get("StatusCode");
                if (code != null && code.isIntegralNumber()) {
                    return code.longValue() == 0 ? new Outcome("SENT", "Feishu accepted")
                            : new Outcome("READY", "Feishu code " + code.longValue());
                }
            }
            return new Outcome("UNKNOWN", "Unrecognized Feishu response");
        } catch (RestClientResponseException e) {
            int status = e.getStatusCode().value();
            return new Outcome(status >= 400 && status < 500 ? "READY" : "UNKNOWN", "HTTP " + status);
        } catch (RestClientException e) {
            return new Outcome("UNKNOWN", "Feishu transport failure");
        }
    }

    private String sign(String timestamp) {
        byte[] signingKey = (timestamp + "\n" + secret).getBytes(StandardCharsets.UTF_8);
        try {
            Mac hmac = Mac.getInstance("HmacSHA256");
            hmac.init(new SecretKeySpec(signingKey, "HmacSHA256"));
            return Base64.getEncoder().encodeToString(hmac.doFinal());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("飞书机器人签名生成失败");
        }
    }

    private static URI parseEndpoint(String webhook) {
        URI uri;
        try {
            uri = URI.create(webhook.strip());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("飞书销售日报 Webhook 地址无效");
        }
        boolean feishu = "https".equalsIgnoreCase(uri.getScheme()) && "open.feishu.cn".equalsIgnoreCase(uri.getHost())
                && uri.getPath().matches("/open-apis/bot/v2/hook/[A-Za-z0-9_-]+");
        boolean localTest = "http".equalsIgnoreCase(uri.getScheme()) && "127.0.0.1".equals(uri.getHost());
        if ((!feishu && !localTest) || uri.getUserInfo() != null || uri.getFragment() != null) {
            throw new IllegalStateException("飞书销售日报需要有效的群机器人 Webhook");
        }
        return uri;
    }

    record Outcome(String state, String detail) {}
}
