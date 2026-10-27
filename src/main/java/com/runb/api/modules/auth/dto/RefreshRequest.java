package com.runb.api.modules.auth.dto;

import jakarta.validation.constraints.NotBlank;

/** access token 재발급 요청 (POST /api/auth/refresh) */
public record RefreshRequest(
        @NotBlank(message = "refresh token 이 필요합니다.")
        String refreshToken
) {

    // 토큰 값이 로그에 남지 않도록 toString 에서 가린다.
    @Override
    public String toString() {
        return "RefreshRequest[refreshToken=***]";
    }
}
