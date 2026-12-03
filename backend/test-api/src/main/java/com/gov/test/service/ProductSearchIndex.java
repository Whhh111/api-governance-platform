package com.gov.test.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.gov.test.mapper.ecommerce.EcommerceMapper;
import com.gov.test.mapper.ecommerce.ProductSearchMapper;
import com.gov.test.mapper.ecommerce.ProductSearchMapper.Change;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import javax.sql.DataSource;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.text.Normalizer;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

@Component
public class ProductSearchIndex {
    private static final Logger log = LoggerFactory.getLogger(ProductSearchIndex.class);
    private static final int BATCH_SIZE = 250;
    private static final int MAX_RESULT_WINDOW = 10_000;
    private static final MediaType NDJSON = MediaType.parseMediaType("application/x-ndjson");

    private final DataSource dataSource;
    private final ProductSearchMapper changes;
    private final EcommerceMapper catalog;
    private final ObjectMapper json;
    private final RestClient http;
    private final String index;
    private final String mapping;
    private final boolean enabled;
    private final AtomicBoolean syncing = new AtomicBoolean();
    private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> new Thread(task, "product-search-index"));
    private volatile boolean ready;
    private volatile long searchRetryAt;

    ProductSearchIndex(@Qualifier("ecommerceDataSource") DataSource dataSource, ProductSearchMapper changes,
                       EcommerceMapper catalog, ObjectMapper json,
                       @Value("${app.product-search.enabled}") boolean enabled,
                       @Value("${app.product-search.url}") URI url,
                       @Value("${app.product-search.index}") String index,
                       @Value("${app.product-search.api-key}") String apiKey,
                       @Value("classpath:search/product-index.json") Resource mapping) throws IOException {
        if (!index.matches("[a-z0-9][a-z0-9_-]{0,100}")) {
            throw new IllegalArgumentException("商品搜索索引名称无效");
        }
        this.dataSource = dataSource;
        this.changes = changes;
        this.catalog = catalog;
        this.json = json;
        this.index = "/" + index;
        this.mapping = mapping.getContentAsString(StandardCharsets.UTF_8);
        this.enabled = enabled;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(850)).build());
        factory.setReadTimeout(Duration.ofMillis(1500));
        var client = RestClient.builder().baseUrl(url.toString()).requestFactory(factory);
        if (!apiKey.isBlank()) client.defaultHeader("Authorization", "ApiKey " + apiKey);
        this.http = client.build();
    }

    public Optional<List<Map<String, Object>>> find(Long categoryId, Long shopId, String keyword,
                                                    BigDecimal minPrice, BigDecimal maxPrice, String sortBy,
                                                    boolean descending, int limit, int offset) {
        if (!ready || System.currentTimeMillis() < searchRetryAt || keyword == null || keyword.isBlank()
                || limit == 0 || (long) offset + limit > MAX_RESULT_WINDOW) return Optional.empty();

        String text = normalize(keyword.strip());
        boolean onSale = "suggest".equals(sortBy) || shopId != null;
        List<Long> ids;
        try {
            var request = searchRequest(categoryId, shopId, text, minPrice, maxPrice, sortBy, descending, limit, offset, onSale);
            JsonNode result = http.post().uri(index + "/_search?allow_partial_search_results=false")
                    .contentType(MediaType.APPLICATION_JSON).body(request).retrieve().body(JsonNode.class);
            if (result == null || result.path("timed_out").asBoolean() || !result.path("hits").path("hits").isArray()) {
                return Optional.empty();
            }
            ids = new ArrayList<>();
            for (JsonNode hit : result.path("hits").path("hits")) ids.add(hit.path("_id").asLong());
        } catch (RestClientException error) {
            searchRetryAt = System.currentTimeMillis() + 3000;
            if (error instanceof HttpClientErrorException.NotFound) ready = false;
            return Optional.empty();
        }

        if (ids.isEmpty()) return Optional.of(List.of());
        var current = new HashMap<Long, Map<String, Object>>();
        for (var row : catalog.selectProductSearchResults(ids, categoryId, shopId, minPrice, maxPrice, onSale)) {
            if (normalize((String) row.get("name")).contains(text)) {
                current.put(((Number) row.get("id")).longValue(), row);
            }
        }
        if (current.size() != ids.size()) return Optional.empty();
        return Optional.of(ids.stream().map(current::get).filter(Objects::nonNull).toList());
    }

    private ObjectNode searchRequest(Long categoryId, Long shopId, String text, BigDecimal minPrice, BigDecimal maxPrice,
                                     String sortBy, boolean descending, int limit, int offset, boolean onSale) {
        var request = json.createObjectNode().put("from", offset).put("size", limit)
                .put("timeout", "750ms").put("_source", false).put("track_total_hits", false);
        var bool = request.putObject("query").putObject("bool");
        var filters = bool.putArray("filter");
        if (text.codePointCount(0, text.length()) <= 2) {
            filters.addObject().putObject("term").put("name.grams", text);
        } else {
            String escaped = text.replace("\\", "\\\\").replace("*", "\\*").replace("?", "\\?");
            filters.addObject().putObject("wildcard").put("name.contains", "*" + escaped + "*");
        }
        if (onSale) filters.addObject().putObject("term").put("status", "on_sale");
        if (categoryId != null) filters.addObject().putObject("term").put("category_id", categoryId);
        if (shopId != null) filters.addObject().putObject("term").put("shop_id", shopId);
        if (minPrice != null || maxPrice != null) {
            var price = filters.addObject().putObject("range").putObject("price");
            if (minPrice != null) price.put("gte", minPrice);
            if (maxPrice != null) price.put("lte", maxPrice);
        }

        var sort = request.putArray("sort");
        if ("suggest".equals(sortBy) || "relevance".equals(sortBy)) {
            var relevance = bool.putArray("should");
            relevance.addObject().putObject("term").putObject("name").put("value", text).put("boost", 8);
            relevance.addObject().putObject("prefix").putObject("name").put("value", text).put("boost", 4);
            sort.addObject().put("_score", "desc");
            sort.addObject().put("sales", "desc");
            sort.addObject().put("id", "asc");
        } else {
            String field = switch (sortBy) {
                case "price", "sales", "rating" -> sortBy;
                default -> "id";
            };
            sort.addObject().putObject(field).put("order", descending ? "desc" : "asc")
                    .put("missing", descending ? "_last" : "_first");
            if (!"id".equals(field)) sort.addObject().put("id", "asc");
        }
        return request;
    }

    @Scheduled(initialDelay = 1500, fixedDelayString = "${app.product-search.sync-interval-ms}")
    void scheduleSync() {
        if (!enabled || worker.isShutdown() || !syncing.compareAndSet(false, true)) return;
        worker.execute(() -> {
            try {
                synchronize();
            } catch (IOException | SQLException | RuntimeException error) {
                ready = false;
                log.warn("Product search index synchronization failed ({})", error.getClass().getSimpleName());
            } finally {
                syncing.set(false);
            }
        });
    }

    private void synchronize() throws SQLException, IOException {
        try (Connection connection = dataSource.getConnection()) {
            String lock = "product-search:" + Integer.toUnsignedString(Objects.hash(connection.getCatalog(), index));
            if (!lockResult(connection, "SELECT GET_LOCK(?, 0)", lock)) return;
            try {
                if (!ready) ensureIndex();
                for (int batch = 0; batch < 3; batch++) {
                    List<Change> pending = changes.pending(BATCH_SIZE);
                    if (!pending.isEmpty()) writeBatch(pending);
                    if (pending.size() < BATCH_SIZE) {
                        if (!ready) log.info("Product search index {} is ready", index);
                        ready = true;
                        break;
                    }
                }
            } finally {
                lockResult(connection, "SELECT RELEASE_LOCK(?)", lock);
            }
        }
    }

    private void ensureIndex() {
        try {
            http.head().uri(index).retrieve().toBodilessEntity();
        } catch (HttpClientErrorException.NotFound missing) {
            // Queue before creating the index so a restart cannot leave a newly created index empty.
            changes.queueExistingProducts();
            http.put().uri(index).contentType(MediaType.APPLICATION_JSON).body(mapping).retrieve().toBodilessEntity();
        }
    }

    private void writeBatch(List<Change> pending) throws IOException {
        StringBuilder body = new StringBuilder();
        for (Change product : pending) {
            String action = product.name() == null ? "delete" : "index";
            body.append(json.writeValueAsString(Map.of(action, Map.of("_id", Long.toString(product.id()))))).append('\n');
            if (product.name() != null) {
                var doc = json.createObjectNode().put("id", product.id()).put("name", normalize(product.name()))
                        .put("status", product.status()).put("category_id", product.categoryId())
                        .put("shop_id", product.shopId()).put("price", product.price())
                        .put("sales", product.sales()).put("rating", product.rating());
                body.append(json.writeValueAsString(doc)).append('\n');
            }
        }
        JsonNode response = http.post().uri(index + "/_bulk?refresh=true").contentType(NDJSON)
                .body(body.toString().getBytes(StandardCharsets.UTF_8)).retrieve().body(JsonNode.class);
        if (response == null || response.path("items").size() != pending.size()) {
            throw new IOException("Incomplete product search index response");
        }
        List<Change> accepted = new ArrayList<>();
        for (int i = 0; i < pending.size(); i++) {
            Change product = pending.get(i);
            boolean delete = product.name() == null;
            JsonNode result = response.path("items").path(i).path(delete ? "delete" : "index");
            int status = result.path("status").asInt();
            if (status / 100 == 2 || (delete && status == 404 && "not_found".equals(result.path("result").asText()))) {
                accepted.add(product);
            }
        }
        if (!accepted.isEmpty()) changes.acknowledge(accepted);
        if (accepted.size() != pending.size()) throw new IOException("Product search index rejected a change");
    }

    private static boolean lockResult(Connection connection, String sql, String lock) throws SQLException {
        try (var statement = connection.prepareStatement(sql)) {
            statement.setString(1, lock);
            try (var result = statement.executeQuery()) {
                return result.next() && result.getInt(1) == 1;
            }
        }
    }

    private static String normalize(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
    }

    @PreDestroy
    void stop() {
        worker.shutdownNow();
    }
}
