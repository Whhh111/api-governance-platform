package com.gov.platform.controller;

import com.gov.platform.common.Result;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/commerce/flash-sale")
public class FlashSaleAdminController {
    private final JdbcTemplate jdbc;

    public FlashSaleAdminController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping
    public Result<Settings> get() {
        Boolean enabled = jdbc.queryForObject("""
                SELECT enabled FROM ecommerce_demo.ec_flash_activity_config WHERE id=1
                """, Boolean.class);
        return Result.ok(new Settings(enabled));
    }

    @PutMapping
    public Result<Settings> update(@Valid @RequestBody Settings settings) {
        jdbc.update("""
                INSERT INTO ecommerce_demo.ec_flash_activity_config (id, enabled) VALUES (1, ?)
                ON DUPLICATE KEY UPDATE enabled=?
                """, settings.enabled(), settings.enabled());
        return Result.ok(settings);
    }

    public record Settings(@NotNull Boolean enabled) {}
}
