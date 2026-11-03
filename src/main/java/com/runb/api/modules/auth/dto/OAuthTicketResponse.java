package com.runb.api.modules.auth.dto;

import java.time.Duration;

/**
 * 소셜 로그인 표(ticket) 발급 결과
 * 소셜 로그인·가입(POST /api/auth/oauth/{provider}) 요청의 token 으로 그대로 보낸다.
 *
 * @param expiresIn token 유효 시간 (초). 이 안에 약관 동의까지 마쳐야 한다
 */
public record OAuthTicketResponse(
        String token,
        long expiresIn
) {

    public static OAuthTicketResponse of(String token, Duration ttl) {
        return new OAuthTicketResponse(token, ttl.toSeconds());
    }

    // 토큰 값이 로그에 남지 않도록 toString 에서 가린다.
    @Override
    public String toString() {
        return "OAuthTicketResponse[token=***, expiresIn=" + expiresIn + "]";
    }
}
