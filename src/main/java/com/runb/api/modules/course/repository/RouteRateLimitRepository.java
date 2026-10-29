package com.runb.api.modules.course.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;

/**
 * 보행자 경로(ORS) 호출 횟수 저장소 (Redis)
 * 키: course:route:{memberId}:{분 단위 시각}, 값: 그 1분 동안 호출한 횟수, TTL: 1분
 * ORS 무료 플랜은 키 하나에 분당·일일 호출 수가 정해져 있어서, 한 회원이 한도를 다 쓰지 못하게 막는 용도다.
 */
@Repository
@RequiredArgsConstructor
public class RouteRateLimitRepository {

    private static final String KEY_PREFIX = "course:route:";
    private static final Duration WINDOW = Duration.ofMinutes(1);

    private final StringRedisTemplate redisTemplate;

    // 이번 1분 동안의 호출 횟수를 1 올리고, 올린 뒤의 횟수를 돌려준다
    public long increment(Long memberId, long epochMinute) {
        String key = KEY_PREFIX + memberId + ":" + epochMinute;
        Long count = redisTemplate.opsForValue().increment(key);
        if (count != null && count == 1) {
            redisTemplate.expire(key, WINDOW);
        }
        return count == null ? 0 : count;
    }
}
