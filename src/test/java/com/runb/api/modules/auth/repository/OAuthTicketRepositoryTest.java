package com.runb.api.modules.auth.repository;

import com.runb.api.modules.auth.oauth.OAuthProvider;
import com.runb.api.modules.auth.oauth.OAuthUserInfo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OAuthTicketRepositoryTest {

    private static final String KEY = "auth:oauth-ticket:kakao:ticket";

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    private OAuthTicketRepository repository;

    @BeforeEach
    void setUp() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        repository = new OAuthTicketRepository(redisTemplate);
    }

    @Test
    void 제공사별_키에_사용자_정보를_TTL_과_함께_저장한다() {
        repository.save("ticket", new OAuthUserInfo(OAuthProvider.KAKAO, "123", "runner@kakao.com", true), Duration.ofMinutes(10));

        verify(valueOperations).set(KEY, "true:123:runner@kakao.com", Duration.ofMinutes(10));
    }

    @Test
    void 이메일이_없어도_저장한다() {
        repository.save("ticket", new OAuthUserInfo(OAuthProvider.KAKAO, "123", null, false), Duration.ofMinutes(10));

        verify(valueOperations).set(KEY, "false:123:", Duration.ofMinutes(10));
    }

    @Test
    void 저장한_값을_사용자_정보로_되돌리고_다시_쓸_수_있게_지우지_않는다() {
        when(valueOperations.get(KEY)).thenReturn("true:123:runner@kakao.com");

        assertThat(repository.find(OAuthProvider.KAKAO, "ticket"))
                .contains(new OAuthUserInfo(OAuthProvider.KAKAO, "123", "runner@kakao.com", true));
        verify(valueOperations, never()).getAndDelete(KEY);
    }

    @Test
    void 이메일이_없던_값은_null_로_되돌린다() {
        when(valueOperations.get(KEY)).thenReturn("false:123:");

        assertThat(repository.find(OAuthProvider.KAKAO, "ticket"))
                .contains(new OAuthUserInfo(OAuthProvider.KAKAO, "123", null, false));
    }

    @Test
    void 표가_없으면_빈_값() {
        when(valueOperations.get(KEY)).thenReturn(null);

        assertThat(repository.find(OAuthProvider.KAKAO, "ticket")).isEmpty();
    }
}
