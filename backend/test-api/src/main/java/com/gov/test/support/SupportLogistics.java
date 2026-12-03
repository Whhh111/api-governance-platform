package com.gov.test.support;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.net.http.HttpClient;
import java.time.Duration;

@Component
class SupportLogistics {
    private final RestTemplate http;
    private final String endpoint;

    SupportLogistics(@Value("${app.support.logistics-origin}") String origin) {
        endpoint = origin + "/logistics-api/lg/shipments/by-order/{orderNo}";
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(3));
        http = new RestTemplate(factory);
    }

    Long findMerchant(String orderNo, long buyerId, String authorization) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.AUTHORIZATION, authorization);
        JsonNode body = http.exchange(endpoint, HttpMethod.GET, new HttpEntity<>(headers), JsonNode.class, orderNo).getBody();
        if (body == null || body.path("code").asInt(-1) != 0) {
            return null;
        }
        JsonNode shipment = body.path("data").path("shipment");
        JsonNode merchant = shipment.path("merchant_id");
        return shipment.path("user_id").asLong() == buyerId && merchant.isIntegralNumber() ? merchant.asLong() : null;
    }
}
