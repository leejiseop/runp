package com.runb.api.modules.auth.dto;

/**
 * 로그인·재발급 결과: 응답 본문 + refresh token
 * refresh token 은 본문에 넣지 않고, 컨트롤러가 HttpOnly 쿠키로 내려준다 (RefreshTokenCookie).
 */
public record AuthResult<T>(
        T body,
        String refreshToken
) {

    // 토큰 값이 로그에 남지 않도록 toString 에서 가린다.
    @Override
    public String toString() {
        return "AuthResult[body=" + body + ", refreshToken=***]";
    }
}
