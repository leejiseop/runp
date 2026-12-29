package com.runb.api.modules.member.repository;

import com.runb.api.modules.member.entity.Member;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface MemberRepository extends JpaRepository<Member, Long> {

    // 탈퇴(soft delete)한 회원은 제외하고 확인한다. (DB 의 부분 unique 인덱스와 같은 기준)
    boolean existsByLoginIdAndDeletedAtIsNull(String loginId);

    boolean existsByEmailAndDeletedAtIsNull(String email);

    /**
     * 탈퇴하지 않은 회원을 잠그고(FOR UPDATE) 가져온다
     * 같은 회원의 동시 요청을 한 줄로 세울 때 쓴다 (예: 매너 평가 2주 재평가 금지가 동시 요청으로 뚫리지 않게)
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM Member m WHERE m.id = :id AND m.deletedAt IS NULL")
    Optional<Member> findByIdForUpdate(@Param("id") Long id);

    // 로그인: 탈퇴하지 않은 회원만 찾는다.
    Optional<Member> findByLoginIdAndDeletedAtIsNull(String loginId);

    // 토큰 재발급: 그 사이 탈퇴했는지 확인한다.
    boolean existsByIdAndDeletedAtIsNull(Long id);

    // 비밀번호 변경 등 로그인한 회원 본인 정보를 바꿀 때: 탈퇴하지 않은 회원만 찾는다.
    Optional<Member> findByIdAndDeletedAtIsNull(Long id);

    // 아이디 찾기: 가입한 이메일로 찾는다. 이메일은 탈퇴하지 않은 회원끼리 겹치지 않는다 (부분 unique 인덱스).
    Optional<Member> findByEmailAndDeletedAtIsNull(String email);
}
