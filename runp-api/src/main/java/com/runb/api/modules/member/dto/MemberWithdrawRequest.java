package com.runb.api.modules.member.dto;

/**
 * 회원 탈퇴 요청 (DELETE /api/members/me)
 * 되돌릴 수 없는 작업이라 로그인 상태여도 비밀번호를 한 번 더 확인한다.
 * 소셜 로그인으로 가입해 비밀번호가 없는 회원은 비워서 보낸다 ({}). 비밀번호가 있는 회원이 비우면 400 (MemberService.withdraw)
 */
public record MemberWithdrawRequest(
        String password
) {

    // 비밀번호가 로그에 남지 않도록 toString 에서 가린다.
    @Override
    public String toString() {
        return "MemberWithdrawRequest[***]";
    }
}
