package com.gov.platform.controller;

import com.gov.platform.common.BusinessException;
import com.gov.platform.common.Result;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/commerce/shops")
public class ShopAdminController {
    private final JdbcTemplate jdbc;
    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder();

    public ShopAdminController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping
    public Result<List<Map<String, Object>>> list() {
        return Result.ok(jdbc.queryForList("""
                SELECT m.id, m.merchant_no, m.shop_name, m.shop_description, m.heat, m.status,
                       (SELECT COUNT(*) FROM ecommerce_demo.ec_product p WHERE p.merchant_id=m.id) AS product_count
                  FROM merchant_demo.mc_merchant m
                 ORDER BY m.heat DESC, m.id
                """));
    }

    @PostMapping
    @Transactional
    public Result<Void> create(@RequestBody @Valid NewShop body) {
        byte[] password = body.ownerPassword().getBytes(StandardCharsets.UTF_8);
        if (password.length > 72) throw new BusinessException("初始密码不得超过 72 字节");
        try {
            jdbc.update("""
                    INSERT INTO merchant_demo.mc_merchant (merchant_no, shop_name, shop_description, heat, status)
                    VALUES (?, ?, ?, ?, ?)
                    """, body.merchantNo(), body.shop().name().strip(), description(body.shop()),
                    body.shop().heat(), body.shop().status());
            jdbc.update("""
                    INSERT INTO merchant_demo.mc_account (username, password, real_name, role, merchant_id, status)
                    SELECT ?, ?, ?, 'admin', id, 'active'
                      FROM merchant_demo.mc_merchant WHERE merchant_no=?
                    """, body.ownerUsername(), passwords.encode(body.ownerPassword()),
                    body.ownerUsername(), body.merchantNo());
        } catch (DuplicateKeyException e) {
            throw new BusinessException("店铺编码或店主账号已存在");
        }
        return Result.ok();
    }

    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable long id, @RequestBody @Valid ShopSettings body) {
        int affected = jdbc.update("""
                UPDATE merchant_demo.mc_merchant
                   SET shop_name=?, shop_description=?, heat=?, status=?
                 WHERE id=?
                """, body.name().strip(), description(body), body.heat(), body.status(), id);
        if (affected == 0) throw new BusinessException("店铺不存在");
        return Result.ok();
    }

    private static String description(ShopSettings body) {
        return body.description() == null ? "" : body.description().strip();
    }

    public record ShopSettings(@NotBlank @Size(max = 128) String name,
                               @Size(max = 500) String description,
                               @NotNull @Min(0) @Max(999999999) Integer heat,
                               @NotNull @Pattern(regexp = "active|frozen") String status) {}

    public record NewShop(@NotNull @Pattern(regexp = "[A-Za-z0-9_-]{2,64}") String merchantNo,
                          @NotNull @Pattern(regexp = "[A-Za-z0-9_.-]{3,64}") String ownerUsername,
                          @NotBlank @Size(min = 8, max = 64) String ownerPassword,
                          @NotNull @Valid ShopSettings shop) {}
}
