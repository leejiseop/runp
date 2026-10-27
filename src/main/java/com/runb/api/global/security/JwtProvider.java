package com.runb.api.global.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/**
 * JWT 발급·검증 (HS256)
 * - access token: 모든 API 의 Authorization: Bearer 헤더에 쓴다. 수명이 짧다 (기본 30분).
 * - refresh token: access token 재발급에만 쓴다 (기본 14일). 서버는 Redis 에도 저장해 두고 비교한다.
 * subject 에는 회원 PK(member_id)를 넣는다.
 */
@Component
public class JwtProvider {

    // HS256 은 키가 256비트(32바이트) 이상이어야 한다.
    private static final int MIN_SECRET_BYTES = 32;

    private static final String TYPE_CLAIM = "type";
    private static final String ACCESS_TYPE = "access";
    private static final String REFRESH_TYPE = "refresh";

    private final SecretKey key;

    @Getter
    private final Duration accessTokenExpiration;

    @Getter
    private final Duration refreshTokenExpiration;

    public JwtProvider(
            @Value("${jwt.secret}") String secret,
            @Value("${jwt.access-token-expiration}") Duration accessTokenExpiration,
            @Value("${jwt.refresh-token-expiration}") Duration refreshTokenExpiration
    ) {
        byte[] secretBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (secretBytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("JWT_SECRET 은 " + MIN_SECRET_BYTES + "바이트(영문 " + MIN_SECRET_BYTES + "자) 이상이어야 합니다.");
        }
        this.key = Keys.hmacShaKeyFor(secretBytes);
        this.accessTokenExpiration = accessTokenExpiration;
        this.refreshTokenExpiration = refreshTokenExpiration;
    }

    public String createAccessToken(Long memberId) {
        return createToken(memberId, ACCESS_TYPE, accessTokenExpiration);
    }

    public String createRefreshToken(Long memberId) {
        return createToken(memberId, REFRESH_TYPE, refreshTokenExpiration);
    }

    /** 유효한 access token 이면 회원 id 를 돌려준다. 서명·만료·종류가 맞지 않으면 JwtException */
    public Long parseAccessToken(String token) {
        return parse(token, ACCESS_TYPE);
    }

    /** 유효한 refresh token 이면 회원 id 를 돌려준다. 서명·만료·종류가 맞지 않으면 JwtException */
    public Long parseRefreshToken(String token) {
        return parse(token, REFRESH_TYPE);
    }

    private String createToken(Long memberId, String type, Duration expiration) {
        Instant now = Instant.now();
        return Jwts.builder()
                // 같은 초에 다시 발급해도 토큰 값이 달라지도록 고유 id 를 넣는다 (refresh token 교체 확인용)
                .id(UUID.randomUUID().toString())
                .subject(String.valueOf(memberId))
                .claim(TYPE_CLAIM, type)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(expiration)))
                .signWith(key)
                .compact();
    }

    private Long parse(String token, String expectedType) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            // refresh token 을 access token 자리에 쓰는 것(또는 그 반대)을 막는다.
            if (!expectedType.equals(claims.get(TYPE_CLAIM, String.class))) {
                throw new JwtException("토큰 종류가 올바르지 않습니다.");
            }
            return Long.valueOf(claims.getSubject());
        } catch (IllegalArgumentException e) {
            // 빈 토큰이거나 subject 가 숫자가 아닌 경우
            throw new JwtException("토큰 형식이 올바르지 않습니다.", e);
        }
    }
}
