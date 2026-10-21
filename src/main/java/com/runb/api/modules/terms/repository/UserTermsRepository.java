package com.runb.api.modules.terms.repository;

import com.runb.api.modules.terms.entity.UserTerms;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface UserTermsRepository extends JpaRepository<UserTerms, Long> {
}
