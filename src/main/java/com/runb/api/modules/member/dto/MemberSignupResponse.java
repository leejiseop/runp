package com.runb.api.modules.member.dto;

import com.runb.api.modules.member.entity.Member;

import java.time.OffsetDateTime;

/** 회원가입 결과. 비밀번호·휴대폰 번호는 내려주지 않는다. */
public record MemberSignupResponse(
        Long id,
        String loginId,
        String email,
        OffsetDateTime createdAt
) {

    public static MemberSignupResponse from(Member member) {
        return new MemberSignupResponse(
                member.getId(),
                member.getLoginId(),
                member.getEmail(),
                member.getCreatedAt()
        );
    }
}
