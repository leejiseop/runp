package com.runb.api.modules.terms.repository;

import com.runb.api.modules.terms.entity.TermsRevision;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface TermsRevisionRepository extends JpaRepository<TermsRevision, Long> {
}
