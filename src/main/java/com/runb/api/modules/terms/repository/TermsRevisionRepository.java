package com.runb.api.modules.terms.repository;

import com.runb.api.modules.terms.entity.TermsRevision;
import com.runb.api.modules.terms.entity.TermsType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface TermsRevisionRepository extends JpaRepository<TermsRevision, Long> {

    // 약관별 가장 최근 개정본. 나중에 추가된(id 가 큰) 개정본을 최신으로 본다.
    @Query("""
            select r from TermsRevision r
            join fetch r.terms t
            where r.deletedAt is null
              and t.deletedAt is null
              and r.id = (
                  select max(r2.id) from TermsRevision r2
                  where r2.terms = t
                    and r2.deletedAt is null
              )
            """)
    List<TermsRevision> findLatestRevisions();

    // 약관 종류 하나의 가장 최근 개정본 (findLatestRevisions 와 같은 기준)
    @Query("""
            select r from TermsRevision r
            join fetch r.terms t
            where t.type = :type
              and r.deletedAt is null
              and t.deletedAt is null
              and r.id = (
                  select max(r2.id) from TermsRevision r2
                  where r2.terms = t
                    and r2.deletedAt is null
              )
            """)
    Optional<TermsRevision> findLatestRevisionByType(@Param("type") TermsType type);

    // 동의 응답에 약관 종류가 필요해서 약관도 함께 가져온다.
    @Query("""
            select r from TermsRevision r
            join fetch r.terms t
            where r.id in :ids
              and r.deletedAt is null
              and t.deletedAt is null
            """)
    List<TermsRevision> findAllWithTermsByIdIn(@Param("ids") Collection<Long> ids);

    Optional<TermsRevision> findByIdAndDeletedAtIsNull(Long id);

    boolean existsByTermsIdAndVersionAndDeletedAtIsNull(Long termsId, String version);
}
