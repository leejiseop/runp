package com.runb.api.modules.crew.repository;

import com.runb.api.modules.crew.entity.CrewParticipant;
import com.runb.api.modules.crew.entity.CrewParticipantId;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface CrewParticipantRepository extends JpaRepository<CrewParticipant, CrewParticipantId> {

    // 참가 취소하지 않은 참가자인지 확인
    boolean existsById_CrewIdAndId_MemberIdAndCanceledAtIsNull(Long crewId, Long memberId);

    // 댓글 작성자들의 모임 닉네임을 한 번에 조회 (참가 취소한 사람 포함)
    List<CrewParticipant> findById_CrewIdAndId_MemberIdIn(Long crewId, Collection<Long> memberIds);

    /**
     * [모임 대기화면용] 참가 취소하지 않은 참가자를 참여한 순서대로 (참가 시각이 같으면 회원 ID 순)
     * 차단 여부: :memberId 가 그 참가자를 차단했는지(해제하지 않은 차단만). 참가자마다 따로 조회하지 않도록 한 쿼리에서 계산한다
     */
    @Query("""
            SELECT new com.runb.api.modules.crew.repository.CrewWaitingParticipant(
                p.member.id, p.randomNickname, p.isHost,
                CASE WHEN EXISTS (
                    SELECT 1 FROM MemberBlock b
                    WHERE b.blocker.id = :memberId AND b.blocked = p.member AND b.deletedAt IS NULL
                ) THEN true ELSE false END)
            FROM CrewParticipant p
            WHERE p.crew.id = :crewId AND p.canceledAt IS NULL
            ORDER BY p.joinedAt ASC, p.member.id ASC
            """)
    List<CrewWaitingParticipant> findWaitingParticipants(@Param("crewId") Long crewId, @Param("memberId") Long memberId);
}
