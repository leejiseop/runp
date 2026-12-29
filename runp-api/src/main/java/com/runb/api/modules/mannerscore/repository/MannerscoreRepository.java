package com.runb.api.modules.mannerscore.repository;

import com.runb.api.modules.mannerscore.entity.Mannerscore;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface MannerscoreRepository extends JpaRepository<Mannerscore, Long> {

    Optional<Mannerscore> findByMemberId(Long memberId);
}
