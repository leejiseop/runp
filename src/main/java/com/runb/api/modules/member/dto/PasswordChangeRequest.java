package com.runb.api.modules.member.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * 비밀번호 변경 요청 (PATCH /api/members/me/password)
 * 현재 비밀번호는 형식 검사를 하지 않는다. 틀리면 서비스에서 "현재 비밀번호가 올바르지 않습니다." 가 된다.
 */
public record PasswordChangeRequest(
        @NotBlank(message = "현재 비밀번호를 입력해 주세요.")
        String currentPassword,

        @NotBlank(message = "새 비밀번호를 입력해 주세요.")
        @Pattern(regexp = PasswordRule.REGEXP, message = "새 " + PasswordRule.MESSAGE)
        String newPassword
) {

    // 비밀번호가 로그에 남지 않도록 toString 에서 가린다.
    @Override
    public String toString() {
        return "PasswordChangeRequest[***]";
    }
}
