package com.runb.api.modules.heartrate.repository;

import com.runb.api.modules.heartrate.entity.HeartrateVote;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface HeartrateVoteRepository extends JpaRepository<HeartrateVote, Long> {
}
