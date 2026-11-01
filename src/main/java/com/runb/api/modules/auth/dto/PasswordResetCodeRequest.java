package com.runb.api.modules.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 비밀번호 찾기 인증번호 받기 (POST /api/auth/password-reset/code)
 * 아이디는 형식 검사를 하지 않는다 (로그인과 같음). 아이디와 이메일이 같은 회원의 것일 때만 메일이 간다.
 */
public record PasswordResetCodeRequest(
        @NotBlank(message = "아이디를 입력해 주세요.")
        String loginId,

        @NotBlank(message = "이메일을 입력해 주세요.")
        @Email(message = "이메일 형식이 올바르지 않습니다.")
        @Size(max = 255, message = "이메일은 255자 이하여야 합니다.")
        String email
) {
}
