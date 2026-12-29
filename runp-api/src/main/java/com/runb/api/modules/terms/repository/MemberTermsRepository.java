package com.runb.api.modules.terms.repository;

import com.runb.api.modules.terms.entity.MemberTerms;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface MemberTermsRepository extends JpaRepository<MemberTerms, Long> {

    // 회원의 동의·철회 이력 전체 (내 약관 동의 내역 계산용). 개정본·약관을 함께 가져온다.
    @Query("""
            select mt from MemberTerms mt
            join fetch mt.termsRevision r
            join fetch r.terms
            where mt.member.id = :memberId
              and mt.deletedAt is null
            """)
    List<MemberTerms> findAllWithRevisionByMemberId(@Param("memberId") Long memberId);

    // 철회하지 않은 동의 (DB 부분 unique 인덱스 uk_member_terms_active 와 같은 기준)
    @Query("""
            select mt from MemberTerms mt
            where mt.member.id = :memberId
              and mt.termsRevision.id in :termsRevisionIds
              and mt.revokedAt is null
              and mt.deletedAt is null
            """)
    List<MemberTerms> findActiveByMemberIdAndTermsRevisionIds(
            @Param("memberId") Long memberId,
            @Param("termsRevisionIds") Collection<Long> termsRevisionIds
    );

    @Query("""
            select mt from MemberTerms mt
            where mt.member.id = :memberId
              and mt.termsRevision.id = :termsRevisionId
              and mt.revokedAt is null
              and mt.deletedAt is null
            """)
    Optional<MemberTerms> findActive(
            @Param("memberId") Long memberId,
            @Param("termsRevisionId") Long termsRevisionId
    );
}
