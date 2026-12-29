package com.runb.api.modules.auth.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.util.Optional;

/**
 * 회원가입 이메일 인증 토큰 저장소 (Redis)
 * 키: auth:signup-email:{토큰}, 값: 인증을 마친 이메일(소문자), TTL: 토큰 유효 시간
 * 회원가입 이메일 인증번호를 맞히면 발급하고, 회원가입이 끝나면 지운다.
 */
@Repository
@RequiredArgsConstructor
public class SignupEmailTokenRepository {

    private static final String KEY_PREFIX = "auth:signup-email:";

    private final StringRedisTemplate redisTemplate;

    public void save(String token, String email, Duration ttl) {
        redisTemplate.opsForValue().set(KEY_PREFIX + token, email, ttl);
    }

    public Optional<String> findEmail(String token) {
        return Optional.ofNullable(redisTemplate.opsForValue().get(KEY_PREFIX + token));
    }

    public void delete(String token) {
        redisTemplate.delete(KEY_PREFIX + token);
    }
}
