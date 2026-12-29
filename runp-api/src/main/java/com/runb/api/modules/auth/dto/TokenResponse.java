package com.runb.api.modules.auth.dto;

import java.time.Duration;

/**
 * 발급한 access token (로그인·재발급 응답)
 * 만료 시간은 초 단위다. 프론트는 accessToken 을 메모리에만 두고 Authorization: Bearer 헤더에 넣어 보낸다.
 * refresh token 은 본문이 아니라 HttpOnly 쿠키로 내려간다 (RefreshTokenCookie).
 */
public record TokenResponse(
        String tokenType,
        String accessToken,
        long accessTokenExpiresIn
) {

    private static final String BEARER = "Bearer";

    public static TokenResponse of(String accessToken, Duration accessTokenExpiration) {
        return new TokenResponse(BEARER, accessToken, accessTokenExpiration.toSeconds());
    }

    // 토큰 값이 로그에 남지 않도록 toString 에서 가린다.
    @Override
    public String toString() {
        return "TokenResponse[tokenType=" + tokenType + ", accessTokenExpiresIn=" + accessTokenExpiresIn + "]";
    }
}
