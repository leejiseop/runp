package com.runb.api.modules.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 이메일 인증번호 확인 (아이디 찾기 POST /api/auth/find-login-id, 비밀번호 찾기 POST /api/auth/password-reset/verify)
 * 인증번호를 받을 때 쓴 이메일을 같이 보낸다.
 */
public record EmailCodeVerifyRequest(
        @NotBlank(message = "이메일을 입력해 주세요.")
        @Email(message = "이메일 형식이 올바르지 않습니다.")
        @Size(max = 255, message = "이메일은 255자 이하여야 합니다.")
        String email,

        @NotBlank(message = "인증번호를 입력해 주세요.")
        @Pattern(regexp = "^\\d{6}$", message = "인증번호 6자리를 입력해 주세요.")
        String code
) {

    // 인증번호가 로그에 남지 않도록 toString 에서 가린다.
    @Override
    public String toString() {
        return "EmailCodeVerifyRequest[email=" + email + ", code=***]";
    }
}
