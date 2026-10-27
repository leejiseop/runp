package com.runb.api.modules.auth.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 로그인 요청 (POST /api/auth/login)
 * 형식 검사는 하지 않는다. 규칙에 맞지 않는 값이면 그냥 "아이디 또는 비밀번호가 올바르지 않습니다" 가 된다.
 */
public record LoginRequest(
        @NotBlank(message = "아이디를 입력해 주세요.")
        String loginId,

        @NotBlank(message = "비밀번호를 입력해 주세요.")
        String password
) {

    // 비밀번호가 로그에 남지 않도록 toString 에서 가린다.
    @Override
    public String toString() {
        return "LoginRequest[loginId=" + loginId + "]";
    }
}
