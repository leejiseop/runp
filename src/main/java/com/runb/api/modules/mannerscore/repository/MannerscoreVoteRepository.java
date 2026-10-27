package com.runb.api.modules.mannerscore.repository;

import com.runb.api.modules.mannerscore.entity.MannerscoreVote;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface MannerscoreVoteRepository extends JpaRepository<MannerscoreVote, Long> {

    /**
     * [2주 재평가 금지 확인용] 이 회원이 이 상대에게 가장 최근에 남긴 평가
     * idx_mannerscore_vote_voter_target (voter_id, target_id, created_at) 인덱스를 탄다
     */
    Optional<MannerscoreVote> findFirstByVoterIdAndTargetIdAndDeletedAtIsNullOrderByCreatedAtDesc(
            Long voterId, Long targetId);
}
