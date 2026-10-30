package com.runb.api.modules.auth.dto;

import java.time.Duration;

/**
 * 비밀번호 찾기 인증번호 확인 결과
 * 새 비밀번호를 저장할 때(POST /api/auth/password-reset) resetToken 을 같이 보낸다. 한 번만 쓸 수 있다.
 *
 * @param expiresIn resetToken 유효 시간 (초)
 */
public record PasswordResetTokenResponse(
        String resetToken,
        long expiresIn
) {

    public static PasswordResetTokenResponse of(String resetToken, Duration ttl) {
        return new PasswordResetTokenResponse(resetToken, ttl.toSeconds());
    }

    // 토큰 값이 로그에 남지 않도록 toString 에서 가린다.
    @Override
    public String toString() {
        return "PasswordResetTokenResponse[resetToken=***, expiresIn=" + expiresIn + "]";
    }
}
