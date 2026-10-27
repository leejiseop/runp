package com.runb.api.global.security;

import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtProviderTest {

    private static final String SECRET = "test-secret-for-jwt-provider-0123456789";

    private final JwtProvider jwtProvider = new JwtProvider(SECRET, Duration.ofMinutes(30), Duration.ofDays(14));

    @Test
    void access_token_에서_회원_id_를_꺼낸다() {
        String accessToken = jwtProvider.createAccessToken(7L);

        assertThat(jwtProvider.parseAccessToken(accessToken)).isEqualTo(7L);
    }

    @Test
    void refresh_token_에서_회원_id_를_꺼낸다() {
        String refreshToken = jwtProvider.createRefreshToken(7L);

        assertThat(jwtProvider.parseRefreshToken(refreshToken)).isEqualTo(7L);
    }

    @Test
    void access_token_과_refresh_token_은_서로_대신_쓸_수_없다() {
        String accessToken = jwtProvider.createAccessToken(7L);
        String refreshToken = jwtProvider.createRefreshToken(7L);

        assertThatThrownBy(() -> jwtProvider.parseAccessToken(refreshToken)).isInstanceOf(JwtException.class);
        assertThatThrownBy(() -> jwtProvider.parseRefreshToken(accessToken)).isInstanceOf(JwtException.class);
    }

    @Test
    void 같은_회원에게_연달아_발급해도_토큰_값은_매번_다르다() {
        assertThat(jwtProvider.createRefreshToken(7L)).isNotEqualTo(jwtProvider.createRefreshToken(7L));
    }

    @Test
    void 만료된_토큰은_거부한다() {
        JwtProvider expired = new JwtProvider(SECRET, Duration.ofSeconds(-1), Duration.ofSeconds(-1));
        String accessToken = expired.createAccessToken(7L);

        assertThatThrownBy(() -> jwtProvider.parseAccessToken(accessToken)).isInstanceOf(JwtException.class);
    }

    @Test
    void 다른_키로_서명한_토큰은_거부한다() {
        JwtProvider other = new JwtProvider("another-secret-for-jwt-provider-987654", Duration.ofMinutes(30), Duration.ofDays(14));
        String accessToken = other.createAccessToken(7L);

        assertThatThrownBy(() -> jwtProvider.parseAccessToken(accessToken)).isInstanceOf(JwtException.class);
    }

    @Test
    void 형식이_잘못된_토큰은_JwtException_으로_거부한다() {
        assertThatThrownBy(() -> jwtProvider.parseAccessToken("not-a-jwt")).isInstanceOf(JwtException.class);
        assertThatThrownBy(() -> jwtProvider.parseAccessToken("")).isInstanceOf(JwtException.class);
    }

    @Test
    void 키가_32바이트보다_짧으면_서버가_뜨지_않는다() {
        assertThatThrownBy(() -> new JwtProvider("CHANGE_ME", Duration.ofMinutes(30), Duration.ofDays(14)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32바이트");
    }
}
