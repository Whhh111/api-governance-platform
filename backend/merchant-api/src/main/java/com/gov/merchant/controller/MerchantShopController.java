package com.gov.merchant.controller;

import com.gov.merchant.common.ApiResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.util.Map;

@RestController
@RequestMapping("/mc/shop")
public class MerchantShopController {
    private final JdbcTemplate jdbc;
    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder();

    public MerchantShopController(@Qualifier("merchantDataSource") DataSource source) {
        this.jdbc = new JdbcTemplate(source);
    }

    @GetMapping
    public Map<String, Object> shop(@RequestAttribute("merchantId") long merchantId,
                                    @RequestAttribute("accountId") long accountId) {
        if (!canManage(merchantId, accountId)) return ApiResponse.fail("仅店铺管理员可管理本店");
        var shop = jdbc.queryForMap("""
                SELECT id, merchant_no, shop_name, shop_description, heat, status FROM mc_merchant WHERE id=?
                """, merchantId);
        var agents = jdbc.queryForList("""
                SELECT id, username, real_name, status FROM mc_account
                WHERE merchant_id=? AND role='support' ORDER BY id
                """, merchantId);
        return ApiResponse.ok(Map.of("shop", shop, "agents", agents));
    }

    @PutMapping
    public Map<String, Object> update(@RequestAttribute("merchantId") long merchantId,
                                      @RequestAttribute("accountId") long accountId,
                                      @RequestBody ShopSettings form) {
        if (!canManage(merchantId, accountId)) return ApiResponse.fail("仅店铺管理员可管理本店");
        String name = text(form.name());
        String description = text(form.description());
        if (name.isEmpty() || name.length() > 128 || description.length() > 500) {
            return ApiResponse.fail("店铺名称需填写且不超过 128 字，简介最长 500 字");
        }
        jdbc.update("UPDATE mc_merchant SET shop_name=?, shop_description=? WHERE id=?",
                name, description, merchantId);
        return ApiResponse.ok("店铺资料已保存");
    }

    @PostMapping("/agents")
    public Map<String, Object> addAgent(@RequestAttribute("merchantId") long merchantId,
                                        @RequestAttribute("accountId") long accountId,
                                        @RequestBody AgentForm form) {
        if (!canManage(merchantId, accountId)) return ApiResponse.fail("仅店铺管理员可添加客服");
        String username = text(form.username());
        String name = text(form.name());
        String password = form.password();
        if (!username.matches("[A-Za-z0-9_.-]{3,64}") || name.isEmpty() || name.length() > 64) {
            return ApiResponse.fail("请填写有效的客服账号和姓名");
        }
        if (password == null || password.isBlank() || password.length() < 8
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            return ApiResponse.fail("客服密码至少 8 个字符，最多 72 字节");
        }
        try {
            jdbc.update("""
                    INSERT INTO mc_account (username, password, real_name, role, merchant_id, status)
                    VALUES (?, ?, ?, 'support', ?, 'active')
                    """, username, passwords.encode(password), name, merchantId);
        } catch (DuplicateKeyException e) {
            return ApiResponse.fail("该账号已被使用");
        }
        return ApiResponse.ok("客服账号已创建");
    }

    private boolean canManage(long merchantId, long accountId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM mc_account WHERE id=? AND merchant_id=?
                              AND role IN ('admin', 'platform_admin') AND status='active')
                """, Boolean.class, accountId, merchantId));
    }

    private static String text(String value) {
        return value == null ? "" : value.strip();
    }

    public record ShopSettings(String name, String description) {}

    public record AgentForm(String username, String name, String password) {}
}
