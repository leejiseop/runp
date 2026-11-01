package com.runb.api.modules.auth.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.util.Optional;

/**
 * 비밀번호 재설정 토큰 저장소 (Redis)
 * 키: auth:password-reset:{토큰}, 값: 회원 id, TTL: 재설정 토큰 유효 시간
 * 비밀번호 찾기 인증번호를 맞히면 발급하고, 새 비밀번호를 저장할 때 한 번 쓰고 지운다.
 */
@Repository
@RequiredArgsConstructor
public class PasswordResetTokenRepository {

    private static final String KEY_PREFIX = "auth:password-reset:";

    private final StringRedisTemplate redisTemplate;

    public void save(String token, Long memberId, Duration ttl) {
        redisTemplate.opsForValue().set(KEY_PREFIX + token, String.valueOf(memberId), ttl);
    }

    // 토큰을 꺼내면서 지운다 (GETDEL) → 같은 토큰으로 두 번 바꿀 수 없다
    public Optional<Long> consume(String token) {
        return Optional.ofNullable(redisTemplate.opsForValue().getAndDelete(KEY_PREFIX + token))
                .map(Long::valueOf);
    }
}
