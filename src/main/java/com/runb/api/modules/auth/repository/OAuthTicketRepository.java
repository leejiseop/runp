package com.runb.api.modules.auth.repository;

import com.runb.api.modules.auth.oauth.OAuthProvider;
import com.runb.api.modules.auth.oauth.OAuthUserInfo;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.util.Optional;

/**
 * 소셜 로그인 표(ticket) 저장소 (Redis)
 * 키: auth:oauth-ticket:{제공사}:{표}, 값: "{이메일 인증 여부}:{제공사 사용자 id}:{이메일}", TTL: 표 유효 시간
 *
 * 인가 코드는 한 번만 쓸 수 있는데, 처음 로그인하면 약관 동의를 받고 같은 값으로 다시 요청해야 한다.
 * 그래서 서버가 코드로 확인한 사용자 정보를 잠시 저장해 두고, 프론트에는 그 표만 준다.
 */
@Repository
@RequiredArgsConstructor
public class OAuthTicketRepository {

    private static final String KEY_PREFIX = "auth:oauth-ticket:";
    private static final String SEPARATOR = ":";

    private final StringRedisTemplate redisTemplate;

    public void save(String ticket, OAuthUserInfo userInfo, Duration ttl) {
        redisTemplate.opsForValue().set(key(userInfo.provider(), ticket), toValue(userInfo), ttl);
    }

    // 약관 동의 후 같은 표로 다시 요청하므로 꺼내도 지우지 않는다 (TTL 이 지나면 사라진다).
    public Optional<OAuthUserInfo> find(OAuthProvider provider, String ticket) {
        return Optional.ofNullable(redisTemplate.opsForValue().get(key(provider, ticket)))
                .map(value -> fromValue(provider, value));
    }

    private String key(OAuthProvider provider, String ticket) {
        return KEY_PREFIX + provider.loginIdPrefix() + SEPARATOR + ticket;
    }

    // 이메일이 없으면 빈 값으로 저장한다. 이메일을 맨 뒤에 둬서 split 개수를 제한하면 이메일 안의 ":" 도 안전하다.
    private String toValue(OAuthUserInfo userInfo) {
        String email = userInfo.email() == null ? "" : userInfo.email();
        return userInfo.emailVerified() + SEPARATOR + userInfo.providerId() + SEPARATOR + email;
    }

    private OAuthUserInfo fromValue(OAuthProvider provider, String value) {
        String[] parts = value.split(SEPARATOR, 3);
        return new OAuthUserInfo(provider, parts[1], parts[2].isEmpty() ? null : parts[2], Boolean.parseBoolean(parts[0]));
    }
}
