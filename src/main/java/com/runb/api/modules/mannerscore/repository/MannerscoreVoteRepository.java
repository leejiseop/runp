package com.runb.api.modules.mannerscore.repository;

import com.runb.api.modules.mannerscore.entity.MannerscoreVote;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface MannerscoreVoteRepository extends JpaRepository<MannerscoreVote, Long> {
}
