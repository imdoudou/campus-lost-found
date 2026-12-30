package com.campus.lostfound.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import com.campus.lostfound.config.CampusProperties;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/**
 * JWT 工具：负责令牌的生成与解析
 */
@Slf4j
@Component
public class JwtUtils {

    private final SecretKey key;
    private final long expire;

    public JwtUtils(CampusProperties properties) {
        this.key = Keys.hmacShaKeyFor(properties.getJwt().getSecret().getBytes(StandardCharsets.UTF_8));
        this.expire = properties.getJwt().getExpire();
    }

    /** 生成令牌 */
    public String generate(Long userId, String username, String role) {
        Date now = new Date();
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("username", username)
                .claim("role", role)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expire))
                .signWith(key)
                .compact();
    }

    /** 解析令牌，非法或过期返回 null */
    public LoginUser parse(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            LoginUser user = new LoginUser();
            user.setUserId(Long.valueOf(claims.getSubject()));
            user.setUsername(claims.get("username", String.class));
            user.setRole(claims.get("role", String.class));
            return user;
        } catch (Exception e) {
            log.debug("令牌解析失败：{}", e.getMessage());
            return null;
        }
    }

    /** 令牌有效期（毫秒） */
    public long getExpire() {
        return expire;
    }
}
