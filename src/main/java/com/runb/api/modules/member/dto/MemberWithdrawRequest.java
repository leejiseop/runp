package com.runb.api.modules.member.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 회원 탈퇴 요청 (DELETE /api/members/me)
 * 되돌릴 수 없는 작업이라 로그인 상태여도 비밀번호를 한 번 더 확인한다.
 */
public record MemberWithdrawRequest(
        @NotBlank(message = "비밀번호를 입력해 주세요.")
        String password
) {

    // 비밀번호가 로그에 남지 않도록 toString 에서 가린다.
    @Override
    public String toString() {
        return "MemberWithdrawRequest[***]";
    }
}
