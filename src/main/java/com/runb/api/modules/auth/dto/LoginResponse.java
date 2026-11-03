package com.runb.api.modules.auth.dto;

import com.runb.api.modules.member.entity.Member;

/** 로그인 결과: 토큰 + 화면에 보여줄 회원 정보. 비밀번호·휴대폰 번호는 내려주지 않는다. */
public record LoginResponse(
        TokenResponse token,
        MemberInfo member
) {

    /**
     * @param hasPassword 소셜 로그인으로 가입해 비밀번호가 없으면 false.
     *                    프론트는 탈퇴 화면에서 비밀번호 입력을 숨기는 데 쓴다 (비밀번호 자체는 내려주지 않는다)
     */
    public record MemberInfo(
            Long id,
            String loginId,
            String email,
            boolean hasPassword
    ) {
    }

    public static LoginResponse of(TokenResponse token, Member member) {
        return new LoginResponse(
                token,
                new MemberInfo(member.getId(), member.getLoginId(), member.getEmail(), member.hasPassword())
        );
    }
}
