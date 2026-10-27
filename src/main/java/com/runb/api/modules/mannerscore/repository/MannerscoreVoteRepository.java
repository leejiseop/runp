package com.runb.api.modules.mannerscore.repository;

import com.runb.api.modules.mannerscore.entity.MannerscoreVote;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface MannerscoreVoteRepository extends JpaRepository<MannerscoreVote, Long> {

    /**
     * [2주 재평가 금지 확인용] 이 회원이 이 상대에게 가장 최근에 남긴 평가
     * idx_mannerscore_vote_voter_target (voter_id, target_id, created_at) 인덱스를 탄다
     */
    Optional<MannerscoreVote> findFirstByVoterIdAndTargetIdAndDeletedAtIsNullOrderByCreatedAtDesc(
            Long voterId, Long targetId);

    /**
     * [매너 점수 반영 배치용] from 이상 to 미만에 평가를 받은 회원 ID 목록 (점수를 다시 계산할 대상)
     */
    @Query("""
            SELECT DISTINCT v.target.id
            FROM MannerscoreVote v
            WHERE v.deletedAt IS NULL
              AND v.createdAt >= :from
              AND v.createdAt < :to
            """)
    List<Long> findTargetIdsVotedBetween(@Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

    /**
     * [매너 점수 반영 배치용] appliedBefore 이전에 받은 평가 중 최근 maxVotes 개의 좋아요/싫어요 수
     * 최근 maxVotes 개만 세서, 넘친 오래된 평가는 점수에서 빠진다 (명세: 1000개 초과 시 오래된 투표 폐기)
     */
    @Query(value = """
            SELECT COUNT(*) FILTER (WHERE v.is_like)     AS "likeCount",
                   COUNT(*) FILTER (WHERE NOT v.is_like) AS "dislikeCount"
            FROM (
                SELECT is_like
                FROM mannerscore_vote
                WHERE target_id = :targetId
                  AND deleted_at IS NULL
                  AND created_at < :appliedBefore
                ORDER BY created_at DESC
                LIMIT :maxVotes
            ) v
            """, nativeQuery = true)
    MannerVoteCount countRecentVotes(
            @Param("targetId") Long targetId,
            @Param("appliedBefore") OffsetDateTime appliedBefore,
            @Param("maxVotes") int maxVotes
    );
}
