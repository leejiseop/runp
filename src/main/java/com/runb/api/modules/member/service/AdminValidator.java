package com.runb.api.modules.member.service;

import com.runb.api.exception.ForbiddenException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * 관리자 API(/api/admin/**)를 호출한 회원이 관리자인지 확인한다.
 * 관리자 기능·화면이 아직 없어서 회원 권한(role)을 따로 두지 않고,
 * 설정(admin.member-ids)에 적은 회원 id 만 관리자로 본다.
 * 로그인 여부(401)는 SecurityConfig 가 먼저 막는다.
 */
@Component
public class AdminValidator {

    private final Set<Long> adminMemberIds;

    public AdminValidator(@Value("${admin.member-ids:}") Set<Long> adminMemberIds) {
        this.adminMemberIds = Set.copyOf(adminMemberIds);
    }

    public void validateAdmin(Long memberId) {
        if (memberId == null || !adminMemberIds.contains(memberId)) {
            throw new ForbiddenException("관리자 권한이 없습니다.");
        }
    }
}
