package com.runb.api.modules.auth.repository;

import com.runb.api.modules.auth.type.EmailCodePurpose;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

/**
 * 이메일 인증번호 저장소 (Redis) — 아이디 찾기 · 비밀번호 찾기 · 회원가입 이메일 인증
 *
 * | 키                                              | 값                         | TTL              |
 * |-------------------------------------------------|----------------------------|------------------|
 * | auth:email-code:{용도}:{이메일}                  | EmailCode ("{회원id}:{번호}") | 인증번호 유효 시간 |
 * | auth:email-code:{용도}:{이메일}:failed           | 틀린 횟수                   | 인증번호 유효 시간 |
 * | auth:email-code:{용도}:{이메일}:cooldown         | 1                          | 재전송 대기 시간   |
 * | auth:email-code-daily:{이메일}:{yyyyMMdd}        | 그날 보낸 횟수 (용도 합계)    | 1일              |
 *
 * 이메일 1개당 용도별로 인증번호 1개만 둔다 → 다시 받으면 이전 인증번호는 쓸 수 없다.
 */
@Repository
@RequiredArgsConstructor
public class EmailCodeRepository {

    private static final String CODE_KEY_PREFIX = "auth:email-code:";
    private static final String DAILY_KEY_PREFIX = "auth:email-code-daily:";
    private static final DateTimeFormatter DAY = DateTimeFormatter.BASIC_ISO_DATE; // yyyyMMdd

    private final StringRedisTemplate redisTemplate;

    // 새 인증번호를 저장한다. 이전 인증번호와 틀린 횟수는 지워진다.
    public void save(EmailCodePurpose purpose, String email, EmailCode emailCode, Duration ttl) {
        redisTemplate.opsForValue().set(codeKey(purpose, email), emailCode.toValue(), ttl);
        redisTemplate.delete(failedKey(purpose, email));
    }

    public Optional<EmailCode> find(EmailCodePurpose purpose, String email) {
        return Optional.ofNullable(redisTemplate.opsForValue().get(codeKey(purpose, email)))
                .map(EmailCode::fromValue);
    }

    // 틀린 횟수를 1 올리고, 올린 뒤의 횟수를 돌려준다
    public long increaseFailedCount(EmailCodePurpose purpose, String email, Duration ttl) {
        return increment(failedKey(purpose, email), ttl);
    }

    /**
     * 인증번호와 틀린 횟수를 지운다.
     * @return 인증번호가 있어서 지웠으면 true — 같은 인증번호로 동시에 두 번 요청하면 한쪽만 true 를 받는다
     */
    public boolean delete(EmailCodePurpose purpose, String email) {
        Boolean deleted = redisTemplate.delete(codeKey(purpose, email));
        redisTemplate.delete(failedKey(purpose, email));
        return Boolean.TRUE.equals(deleted);
    }

    /**
     * 재전송 대기 시간을 시작한다.
     * @return 대기 중이 아니어서 새로 시작했으면 true, 아직 대기 중이면 false
     */
    public boolean startCooldown(EmailCodePurpose purpose, String email, Duration cooldown) {
        return Boolean.TRUE.equals(redisTemplate.opsForValue().setIfAbsent(cooldownKey(purpose, email), "1", cooldown));
    }

    // 그날 보낸 횟수를 1 올리고, 올린 뒤의 횟수를 돌려준다 (용도와 상관없이 이메일 기준)
    public long increaseDailyCount(String email, LocalDate today) {
        return increment(DAILY_KEY_PREFIX + email + ":" + today.format(DAY), Duration.ofDays(1));
    }

    private long increment(String key, Duration ttl) {
        Long count = redisTemplate.opsForValue().increment(key);
        if (count != null && count == 1) {
            redisTemplate.expire(key, ttl);
        }
        return count == null ? 0 : count;
    }

    private String codeKey(EmailCodePurpose purpose, String email) {
        return CODE_KEY_PREFIX + purpose.getKey() + ":" + email;
    }

    private String failedKey(EmailCodePurpose purpose, String email) {
        return codeKey(purpose, email) + ":failed";
    }

    private String cooldownKey(EmailCodePurpose purpose, String email) {
        return codeKey(purpose, email) + ":cooldown";
    }
}
