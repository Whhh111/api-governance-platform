package com.gov.merchant.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gov.merchant.common.ApiResponse;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class JwtInterceptor implements HandlerInterceptor {

    private final JwtUtil jwtUtil;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public JwtInterceptor(JwtUtil jwtUtil) {
        this.jwtUtil = jwtUtil;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        String auth = request.getHeader("Authorization");
        if (auth == null || !auth.startsWith("Bearer ")) {
            unauthorized(response, "请先登录");
            return false;
        }
        try {
            Claims c = jwtUtil.parse(auth.substring(7));
            request.setAttribute("accountId", Long.valueOf(c.getSubject()));
            request.setAttribute("username", c.get("username", String.class));
            Object mid = c.get("merchantId");
            request.setAttribute("merchantId", mid == null ? null : Long.valueOf(String.valueOf(mid)));
            return true;
        } catch (Exception e) {
            unauthorized(response, "登录已过期，请重新登录");
            return false;
        }
    }

    private void unauthorized(HttpServletResponse response, String message) throws Exception {
        response.setStatus(401);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(ApiResponse.fail(message)));
    }
}
