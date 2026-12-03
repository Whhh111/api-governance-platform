package com.gov.platform.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gov.platform.common.BusinessException;
import com.gov.platform.common.Result;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/commerce/home-carousel")
public class HomeCarouselAdminController {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public HomeCarouselAdminController(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @GetMapping
    public Result<List<Map<String, Object>>> list() {
        return Result.ok(jdbc.queryForList("""
                SELECT slide.product_id AS productId, p.name AS productName, slide.title, slide.subtitle,
                       slide.poster_url AS posterUrl, slide.enabled,
                       IF(p.status='on_sale' AND (p.merchant_id IS NULL OR m.id IS NOT NULL), 1, 0) AS sellable
                  FROM ecommerce_demo.ec_home_carousel config
                  JOIN JSON_TABLE(config.slides, '$[*]' COLUMNS (
                         position FOR ORDINALITY,
                         product_id BIGINT PATH '$.productId',
                         title VARCHAR(90) PATH '$.title',
                         subtitle VARCHAR(160) PATH '$.subtitle',
                         poster_url VARCHAR(2048) PATH '$.posterUrl',
                         enabled TINYINT PATH '$.enabled'
                       )) slide
                  LEFT JOIN ecommerce_demo.ec_product p ON p.id=slide.product_id
                  LEFT JOIN merchant_demo.mc_merchant m ON m.id=p.merchant_id AND m.status='active'
                 WHERE config.id=1
                 ORDER BY slide.position
                """));
    }

    @GetMapping("/products")
    public Result<List<Map<String, Object>>> products(@RequestParam(defaultValue = "") @Size(max = 200) String q) {
        String term = "%" + q.strip().replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
        return Result.ok(jdbc.queryForList("""
                SELECT p.id, p.name, p.sku
                  FROM ecommerce_demo.ec_product p
                  LEFT JOIN merchant_demo.mc_merchant m ON m.id=p.merchant_id AND m.status='active'
                 WHERE p.status='on_sale' AND (p.merchant_id IS NULL OR m.id IS NOT NULL)
                   AND (p.name LIKE ? ESCAPE '!' OR p.sku LIKE ? ESCAPE '!')
                 ORDER BY p.sales DESC, p.id DESC LIMIT 30
                """, term, term));
    }

    @PutMapping
    public Result<Void> save(@Valid @RequestBody Carousel carousel) throws JsonProcessingException {
        var products = new HashSet<Long>();
        for (Slide slide : carousel.slides()) {
            if (!products.add(slide.productId())) throw new BusinessException("同一个商品只能配置一张轮播图");
            if (slide.posterUrl() != null && !slide.posterUrl().isBlank() && !validImageUrl(slide.posterUrl().strip())) {
                throw new BusinessException("海报地址须为有效的 HTTPS 图片链接");
            }
        }
        List<Slide> slides = carousel.slides().stream()
                .map(s -> new Slide(s.productId(), clean(s.title()), clean(s.subtitle()), clean(s.posterUrl()), s.enabled()))
                .toList();
        String payload = json.writeValueAsString(slides);
        jdbc.update("""
                INSERT INTO ecommerce_demo.ec_home_carousel (id, slides) VALUES (1, ?)
                ON DUPLICATE KEY UPDATE slides=?
                """, payload, payload);
        return Result.ok();
    }

    private static boolean validImageUrl(String url) {
        try {
            URI parsed = URI.create(url);
            return "https".equalsIgnoreCase(parsed.getScheme()) && parsed.getHost() != null
                    && parsed.getUserInfo() == null;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static String clean(String value) {
        return value == null ? "" : value.strip();
    }

    public record Carousel(@NotNull @Size(max = 10) List<@NotNull @Valid Slide> slides) {}

    public record Slide(@NotNull @Positive Long productId,
                        @Size(max = 90) String title,
                        @Size(max = 160) String subtitle,
                        @Size(max = 2048) String posterUrl,
                        @NotNull Boolean enabled) {}
}
