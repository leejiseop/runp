package com.runb.api.modules.auth.dto;

import java.time.Duration;

/**
 * 발급한 토큰 (로그인·재발급 응답)
 * 만료 시간은 초 단위다. 프론트는 accessToken 을 Authorization: Bearer 헤더에 넣어 보낸다.
 */
public record TokenResponse(
        String tokenType,
        String accessToken,
        long accessTokenExpiresIn,
        String refreshToken,
        long refreshTokenExpiresIn
) {

    private static final String BEARER = "Bearer";

    public static TokenResponse of(String accessToken, Duration accessTokenExpiration,
                                   String refreshToken, Duration refreshTokenExpiration) {
        return new TokenResponse(
                BEARER,
                accessToken,
                accessTokenExpiration.toSeconds(),
                refreshToken,
                refreshTokenExpiration.toSeconds()
        );
    }

    // 토큰 값이 로그에 남지 않도록 toString 에서 가린다.
    @Override
    public String toString() {
        return "TokenResponse[tokenType=" + tokenType + ", accessTokenExpiresIn=" + accessTokenExpiresIn
                + ", refreshTokenExpiresIn=" + refreshTokenExpiresIn + "]";
    }
}
