package com.gov.test.service;

import com.gov.test.mapper.ecommerce.EcommerceMapper;
import com.gov.test.mapper.ecommerce.EcommerceMapper.ProductSales;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations.TypedTuple;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class ProductSalesRanking {

    private static final Logger log = LoggerFactory.getLogger(ProductSalesRanking.class);
    private static final int TTL_SECONDS = 15;
    private static final int MAX_RANKED_PRODUCTS = 100;
    private static final DefaultRedisScript<Long> SEED = new DefaultRedisScript<>();

    static {
        SEED.setLocation(new ClassPathResource("redis/product-sales-ranking.lua"));
        SEED.setResultType(Long.class);
    }

    private final EcommerceMapper mapper;
    private final StringRedisTemplate redis;
    private final boolean enabled;
    private final String key;
    private volatile long retryAfter;

    public ProductSalesRanking(EcommerceMapper mapper, StringRedisTemplate redis,
                               @Value("${app.redis.enabled:true}") boolean enabled,
                               @Value("${app.redis.key-prefix:api-governance:v1:}") String keyPrefix) {
        this.mapper = mapper;
        this.redis = redis;
        this.enabled = enabled;
        this.key = keyPrefix + "ecommerce:sales-ranking";
    }

    public List<Map<String, Object>> topProducts(int requestedLimit) {
        int limit = Math.max(1, Math.min(requestedLimit, MAX_RANKED_PRODUCTS));
        if (enabled && System.currentTimeMillis() >= retryAfter) {
            Set<TypedTuple<String>> ranked = readRanking(limit);
            if (ranked != null && !ranked.isEmpty()) {
                return loadProducts(ranked);
            }
        }
        return mapper.selectSalesRankingFallback(limit);
    }

    private Set<TypedTuple<String>> readRanking(int limit) {
        try {
            var zset = redis.opsForZSet();
            var ranked = zset.reverseRangeWithScores(key, 0, limit - 1L);
            if (ranked != null && !ranked.isEmpty()) return ranked;

            List<ProductSales> scores = mapper.selectSalesRankingScores(MAX_RANKED_PRODUCTS);
            if (scores.isEmpty()) return Set.of();
            List<String> args = new ArrayList<>(scores.size() * 2 + 1);
            args.add(Integer.toString(TTL_SECONDS));
            for (ProductSales score : scores) {
                args.add(score.sales().toString());
                // ZREVRANGE compares equal scores by reverse lexicographical member order.
                args.add(String.format(Locale.ROOT, "%019d", score.id()));
            }
            redis.execute(SEED, List.of(key), args.toArray());
            return zset.reverseRangeWithScores(key, 0, limit - 1L);
        } catch (DataAccessException e) {
            retryAfter = System.currentTimeMillis() + 5000;
            log.debug("Redis 销量榜暂不可用，回源数据库", e);
            return null;
        }
    }

    private List<Map<String, Object>> loadProducts(Set<TypedTuple<String>> ranked) {
        List<Long> ids = ranked.stream().map(entry -> Long.valueOf(entry.getValue())).toList();
        Map<Long, Map<String, Object>> products = new HashMap<>();
        for (Map<String, Object> product : mapper.selectSalesRankingProducts(ids)) {
            products.put(((Number) product.get("id")).longValue(), product);
        }

        List<Map<String, Object>> result = new ArrayList<>(products.size());
        for (TypedTuple<String> entry : ranked) {
            Map<String, Object> product = products.get(Long.valueOf(entry.getValue()));
            if (product != null) {
                product.put("sales", entry.getScore().longValue());
                result.add(product);
            }
        }
        return result;
    }
}
