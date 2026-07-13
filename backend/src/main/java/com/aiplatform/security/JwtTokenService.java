package com.aiplatform.security;

import com.aiplatform.model.UserProfile;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.List;

@Service
public class JwtTokenService {
    private final SecretKey key;
    private final long accessTokenSeconds;
    private final long refreshTokenSeconds;
    private final JdbcTemplate jdbc;

    public JwtTokenService(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.access-token-seconds}") long accessTokenSeconds,
            @Value("${app.jwt.refresh-token-seconds}") long refreshTokenSeconds,
            JdbcTemplate jdbc
    ) {
        this.key = Keys.hmacShaKeyFor(normalizeSecret(secret).getBytes(StandardCharsets.UTF_8));
        this.accessTokenSeconds = accessTokenSeconds;
        this.refreshTokenSeconds = refreshTokenSeconds;
        this.jdbc = jdbc;
    }

    public String createAccessToken(UserProfile user) {
        return createToken(user, settingLong("jwt.access_token_seconds", accessTokenSeconds), "access");
    }

    public String createRefreshToken(UserProfile user) {
        return createToken(user, settingLong("jwt.refresh_token_seconds", refreshTokenSeconds), "refresh");
    }

    public Claims parse(String token) {
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
    }

    public long accessTokenSeconds() {
        return settingLong("jwt.access_token_seconds", accessTokenSeconds);
    }

    private String createToken(UserProfile user, long seconds, String tokenType) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(user.id))
                .claims(Map.of(
                        "nickname", user.nickname,
                        "role", user.role,
                        "tokenType", tokenType
                ))
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(seconds)))
                .signWith(key)
                .compact();
    }

    private String normalizeSecret(String secret) {
        if (secret.length() >= 32) {
            return secret;
        }
        return (secret + "00000000000000000000000000000000").substring(0, 32);
    }

    private long settingLong(String key, long fallback) {
        try {
            List<String> values = jdbc.queryForList(
                    "SELECT setting_value FROM system_setting WHERE setting_key = ?",
                    String.class,
                    key
            );
            return values.isEmpty() ? fallback : Math.max(60, Long.parseLong(values.get(0)));
        } catch (RuntimeException ex) {
            return fallback;
        }
    }
}
