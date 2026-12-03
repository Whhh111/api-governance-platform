package com.gov.merchant.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.util.Date;

@Component
public class JwtUtil {

    private final Key key;
    private final long expirationMs;

    public JwtUtil(@Value("${app.jwt.secret}") String secret,
                   @Value("${app.jwt.expiration-ms}") long expirationMs) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationMs = expirationMs;
    }

    public String generate(Long accountId, String username, Long merchantId, String role) {
        return generate(accountId, username, merchantId, role, new Date(System.currentTimeMillis() + expirationMs), false);
    }

    public String generateShopScope(long accountId, String username, long merchantId, Date expiresAt) {
        return generate(accountId, username, merchantId, "platform_admin", expiresAt, true);
    }

    private String generate(Long accountId, String username, Long merchantId, String role, Date expiresAt, boolean shopScope) {
        Date now = new Date();
        return Jwts.builder()
                .setSubject(String.valueOf(accountId))
                .claim("username", username)
                .claim("merchantId", merchantId)
                .claim("role", role)
                .claim("shopScope", shopScope)
                .setIssuedAt(now)
                .setExpiration(expiresAt)
                .signWith(key, SignatureAlgorithm.HS256)
                .compact();
    }

    public Claims parse(String token) {
        return Jwts.parserBuilder().setSigningKey(key).build().parseClaimsJws(token).getBody();
    }
}
