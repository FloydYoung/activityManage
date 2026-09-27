package com.xingong.activitymanage.common.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;

/**
 * JWT 工具类：生成与解析 token
 */
@Component
public class JwtUtils {

    @Value("${token.secret}")
    private String secret;

    /** 过期时间（分钟） */
    @Value("${token.expire-time}")
    private long expireMinutes;

    private SecretKey getKey() {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 生成 token（jti 为随机 uuid，作为 Redis 登录态的 key）
     */
    public String createToken(LoginUser loginUser) {
        String uuid = UUID.randomUUID().toString().replace("-", "");
        long now = System.currentTimeMillis();
        Date expireDate = new Date(now + expireMinutes * 60 * 1000L);
        return Jwts.builder()
                .id(uuid)
                .subject(String.valueOf(loginUser.getUserId()))
                .claim("username", loginUser.getUsername())
                .issuedAt(new Date(now))
                .expiration(expireDate)
                .signWith(getKey(), Jwts.SIG.HS256)
                .compact();
    }

    /**
     * 解析 token，非法或过期会抛出异常
     */
    public Claims parseToken(String token) {
        return Jwts.parser().verifyWith(getKey()).build().parseSignedClaims(token).getPayload();
    }

    /**
     * 获取 token 的 uuid（Redis key 后缀）
     */
    public String getUuid(String token) {
        return parseToken(token).getId();
    }

    /**
     * 获取 token 中的用户ID
     */
    public Long getUserId(String token) {
        return Long.valueOf(parseToken(token).getSubject());
    }

    public long getExpireMinutes() {
        return expireMinutes;
    }
}
