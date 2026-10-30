package com.runb.api.modules.crew.repository;

import com.runb.api.modules.crew.entity.CrewParticipant;
import com.runb.api.modules.crew.entity.CrewParticipantId;
import java.time.OffsetDateTime;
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
     * [모임 참가·나가기용] 이 모임의 참가 기록 전체 (나간 사람 포함) 를 참가 순서대로 (참가 시각이 같으면 회원 ID 순)
     * 현재 인원, 닉네임 중복 확인, 재참가 여부, 방장 위임 대상을 이 한 번의 조회로 계산한다 (정원이 작아 행 수가 적다)
     */
    @Query("""
            SELECT p FROM CrewParticipant p
            WHERE p.crew.id = :crewId
            ORDER BY p.joinedAt ASC, p.member.id ASC
            """)
    List<CrewParticipant> findAllByCrewIdInJoinOrder(@Param("crewId") Long crewId);

    /**
     * [모임 참가용] 출발 전인(아직 출발 시각이 안 된) 다른 모임에 참가 중인지
     * 삭제된 모임과 참가 취소한 모임은 세지 않는다
     */
    @Query("""
            SELECT COUNT(p) > 0 FROM CrewParticipant p
            JOIN p.crew c
            WHERE p.member.id = :memberId
              AND p.canceledAt IS NULL
              AND c.id <> :crewId
              AND c.deletedAt IS NULL
              AND c.startAt > :now
            """)
    boolean existsInOtherUpcomingCrew(@Param("memberId") Long memberId, @Param("crewId") Long crewId,
                                      @Param("now") OffsetDateTime now);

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
