package com.runb.api.modules.auth.dto;

import com.runb.api.modules.member.entity.Member;

/** 로그인 결과: 토큰 + 화면에 보여줄 회원 정보. 비밀번호·휴대폰 번호는 내려주지 않는다. */
public record LoginResponse(
        TokenResponse token,
        MemberInfo member
) {

    public record MemberInfo(
            Long id,
            String loginId,
            String email
    ) {
    }

    public static LoginResponse of(TokenResponse token, Member member) {
        return new LoginResponse(
                token,
                new MemberInfo(member.getId(), member.getLoginId(), member.getEmail())
        );
    }
}
