package com.runb.api.modules.terms.repository;

import com.runb.api.modules.terms.entity.Terms;
import com.runb.api.modules.terms.entity.TermsType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface TermsRepository extends JpaRepository<Terms, Long> {

    boolean existsByTypeAndDeletedAtIsNull(TermsType type);

    Optional<Terms> findByIdAndDeletedAtIsNull(Long id);
}
