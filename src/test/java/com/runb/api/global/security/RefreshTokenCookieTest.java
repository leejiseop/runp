package com.runb.api.global.security;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseCookie;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RefreshTokenCookieTest {

    @Test
    void refresh_token_쿠키는_HttpOnly_이고_재발급_경로에만_실린다() {
        RefreshTokenCookie cookie = new RefreshTokenCookie(Duration.ofDays(14), true, "Lax");

        ResponseCookie created = cookie.create("refresh");

        assertThat(created.getName()).isEqualTo("refresh_token");
        assertThat(created.getValue()).isEqualTo("refresh");
        assertThat(created.isHttpOnly()).isTrue();
        assertThat(created.isSecure()).isTrue();
        assertThat(created.getSameSite()).isEqualTo("Lax");
        assertThat(created.getPath()).isEqualTo("/api/auth");
        assertThat(created.getMaxAge()).isEqualTo(Duration.ofDays(14));
    }

    @Test
    void 지우는_쿠키는_같은_경로에_수명이_0이다() {
        RefreshTokenCookie cookie = new RefreshTokenCookie(Duration.ofDays(14), true, "Lax");

        ResponseCookie expired = cookie.expire();

        assertThat(expired.getName()).isEqualTo("refresh_token");
        assertThat(expired.getValue()).isEmpty();
        assertThat(expired.getPath()).isEqualTo("/api/auth");
        assertThat(expired.getMaxAge()).isEqualTo(Duration.ZERO);
    }

    @Test
    void SameSite_None_인데_Secure_가_아니면_기동하지_않는다() {
        assertThatThrownBy(() -> new RefreshTokenCookie(Duration.ofDays(14), false, "None"))
                .isInstanceOf(IllegalStateException.class);
    }
}
