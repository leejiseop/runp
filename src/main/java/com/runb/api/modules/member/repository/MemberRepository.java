package com.runb.api.modules.member.repository;

import com.runb.api.modules.member.entity.Member;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface MemberRepository extends JpaRepository<Member, Long> {

    // 탈퇴(soft delete)한 회원은 제외하고 확인한다. (DB 의 부분 unique 인덱스와 같은 기준)
    boolean existsByLoginIdAndDeletedAtIsNull(String loginId);

    boolean existsByEmailAndDeletedAtIsNull(String email);
}
