package com.runb.api.modules.terms.repository;

import com.runb.api.modules.terms.entity.TermsRevision;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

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
}
