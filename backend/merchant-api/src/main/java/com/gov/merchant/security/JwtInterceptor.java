package com.gov.merchant.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gov.merchant.common.ApiResponse;
import com.gov.merchant.mapper.merchant.MerchantMapper;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class JwtInterceptor implements HandlerInterceptor {

    private final JwtUtil jwtUtil;
    private final MerchantMapper mapper;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public JwtInterceptor(JwtUtil jwtUtil, MerchantMapper mapper) {
        this.jwtUtil = jwtUtil;
        this.mapper = mapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        String auth = request.getHeader("Authorization");
        if (auth == null || !auth.startsWith("Bearer ")) {
            unauthorized(response, "请先登录");
            return false;
        }
        Claims claims;
        try {
            claims = jwtUtil.parse(auth.substring(7));
        } catch (io.jsonwebtoken.JwtException | IllegalArgumentException e) {
            unauthorized(response, "登录已过期，请重新登录");
            return false;
        }
        Object merchantId = claims.get("merchantId");
        if (!(merchantId instanceof Number shop) || shop.longValue() <= 0) {
            unauthorized(response, "请使用商家账号登录");
            return false;
        }
        long accountId = Long.parseLong(claims.getSubject());
        String role = claims.get("role", String.class);
        if ("support".equals(role)) {
            forbidden(response, "客服账号只可使用电商客服工作台");
            return false;
        }
        if (Boolean.TRUE.equals(claims.get("shopScope", Boolean.class))
                && (!"platform_admin".equals(role) || mapper.selectPlatformAccount(accountId) == null || !allowsScopedRequest(request))) {
            forbidden(response, "当前店铺会话只可处理订单和电商客服");
            return false;
        }
        request.setAttribute("accountId", accountId);
        request.setAttribute("username", claims.get("username", String.class));
        request.setAttribute("merchantId", shop.longValue());
        request.setAttribute("sessionExpiresAt", claims.getExpiration());
        return true;
    }

    private static boolean allowsScopedRequest(HttpServletRequest request) {
        String path = request.getServletPath();
        return switch (request.getMethod()) {
            case "GET" -> switch (path) {
                case "/mc/orders", "/mc/orders/notifications", "/mc/delivery-notices", "/mc/carriers" -> true;
                default -> false;
            };
            case "POST" -> path.equals("/mc/auth/shop-scope") || path.equals("/mc/delivery-notices");
            default -> false;
        };
    }

    private void forbidden(HttpServletResponse response, String message) throws Exception {
        response.setStatus(403);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(ApiResponse.fail(message)));
    }

    private void unauthorized(HttpServletResponse response, String message) throws Exception {
        response.setStatus(401);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(ApiResponse.fail(message)));
    }
}
