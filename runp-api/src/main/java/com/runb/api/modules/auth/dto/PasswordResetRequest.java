package com.runb.api.modules.auth.dto;

import com.runb.api.modules.member.dto.PasswordRule;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * 새 비밀번호 저장 (POST /api/auth/password-reset)
 * resetToken 은 비밀번호 찾기 인증번호를 확인하면 받는다 (PasswordResetTokenResponse).
 */
public record PasswordResetRequest(
        @NotBlank(message = "비밀번호 재설정 정보가 없습니다. 처음부터 다시 진행해 주세요.")
        String resetToken,

        // 규칙은 PasswordRule 참고 (회원가입·비밀번호 변경과 같은 규칙)
        @NotBlank(message = "새 비밀번호를 입력해 주세요.")
        @Pattern(regexp = PasswordRule.REGEXP, message = "새 " + PasswordRule.MESSAGE)
        String newPassword
) {

    // 토큰·비밀번호가 로그에 남지 않도록 toString 에서 가린다.
    @Override
    public String toString() {
        return "PasswordResetRequest[***]";
    }
}
