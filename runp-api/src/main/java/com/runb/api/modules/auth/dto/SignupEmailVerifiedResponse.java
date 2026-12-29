package com.runb.api.modules.auth.dto;

import java.time.Duration;

/**
 * 회원가입 이메일 인증번호 확인 결과
 * 회원가입 요청(POST /api/members)에 emailVerificationToken 으로 같이 보낸다. 가입이 끝나면 다시 쓸 수 없다.
 *
 * @param expiresIn emailVerificationToken 유효 시간 (초). 이 안에 나머지 가입 정보를 입력해 가입해야 한다
 */
public record SignupEmailVerifiedResponse(
        String emailVerificationToken,
        long expiresIn
) {

    public static SignupEmailVerifiedResponse of(String emailVerificationToken, Duration ttl) {
        return new SignupEmailVerifiedResponse(emailVerificationToken, ttl.toSeconds());
    }

    // 토큰 값이 로그에 남지 않도록 toString 에서 가린다.
    @Override
    public String toString() {
        return "SignupEmailVerifiedResponse[emailVerificationToken=***, expiresIn=" + expiresIn + "]";
    }
}
