package com.runb.api.global.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * refresh token 을 담는 쿠키
 * - HttpOnly: 브라우저 JS 가 읽을 수 없다 → XSS 로 refresh token 을 훔쳐 가지 못한다.
 * - 탭을 닫거나 OS 가 브라우저를 강제로 종료해도 남아 있어서, 다시 열면 재발급으로 로그인이 이어진다.
 * - Path=/api/auth: 재발급·로그아웃 API 에만 실려 가고, 다른 API 요청에는 붙지 않는다.
 */
@Component
public class RefreshTokenCookie {

    public static final String NAME = "refresh_token";
    private static final String PATH = "/api/auth";
    private static final String SAME_SITE_NONE = "None";

    private final Duration maxAge;
    private final boolean secure;
    private final String sameSite;

    public RefreshTokenCookie(
            @Value("${jwt.refresh-token-expiration}") Duration maxAge,
            @Value("${jwt.refresh-cookie.secure}") boolean secure,
            @Value("${jwt.refresh-cookie.same-site}") String sameSite
    ) {
        // 브라우저는 Secure 없는 SameSite=None 쿠키를 버린다. 설정 실수를 기동할 때 알 수 있게 막는다.
        if (SAME_SITE_NONE.equalsIgnoreCase(sameSite) && !secure) {
            throw new IllegalStateException("JWT_REFRESH_COOKIE_SAME_SITE=None 이면 JWT_REFRESH_COOKIE_SECURE=true 여야 합니다.");
        }
        this.maxAge = maxAge;
        this.secure = secure;
        this.sameSite = sameSite;
    }

    /** 로그인·재발급 응답에 붙일 쿠키 (수명 = refresh token 수명) */
    public ResponseCookie create(String refreshToken) {
        return builder(refreshToken).maxAge(maxAge).build();
    }

    /** 로그아웃 응답에 붙여 브라우저의 쿠키를 지운다 */
    public ResponseCookie expire() {
        return builder("").maxAge(Duration.ZERO).build();
    }

    private ResponseCookie.ResponseCookieBuilder builder(String value) {
        return ResponseCookie.from(NAME, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite(sameSite)
                .path(PATH);
    }
}
