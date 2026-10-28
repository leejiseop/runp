package com.runb.api.modules.member.repository;

import com.runb.api.modules.member.dto.MemberBlockResponse;
import com.runb.api.modules.member.entity.MemberBlock;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface MemberBlockRepository extends JpaRepository<MemberBlock, Long> {

    /**
     * 차단 목록 첫 페이지 (최근 차단한 순)
     * 모임·코스·당시 닉네임을 한 번의 쿼리로 가져온다 (항목마다 따로 조회하는 N+1 방지)
     * 모임 밖에서 한 차단(crew 가 null)도 나오도록 LEFT JOIN 한다.
     */
    @Query("""
            SELECT new com.runb.api.modules.member.dto.MemberBlockResponse(
                    b.id, p.randomNickname, co.id, co.name, c.startAt, b.createdAt)
            FROM MemberBlock b
            LEFT JOIN b.crew c
            LEFT JOIN c.course co
            LEFT JOIN CrewParticipant p ON p.crew = c AND p.member = b.blocked
            WHERE b.blocker.id = :blockerId AND b.deletedAt IS NULL
            ORDER BY b.id DESC
            """)
    List<MemberBlockResponse> findBlocks(@Param("blockerId") Long blockerId, Limit limit);

    /** 차단 목록 다음 페이지: cursor(이전 응답의 마지막 blockId)보다 작은 ID 만 */
    @Query("""
            SELECT new com.runb.api.modules.member.dto.MemberBlockResponse(
                    b.id, p.randomNickname, co.id, co.name, c.startAt, b.createdAt)
            FROM MemberBlock b
            LEFT JOIN b.crew c
            LEFT JOIN c.course co
            LEFT JOIN CrewParticipant p ON p.crew = c AND p.member = b.blocked
            WHERE b.blocker.id = :blockerId AND b.deletedAt IS NULL AND b.id < :cursor
            ORDER BY b.id DESC
            """)
    List<MemberBlockResponse> findBlocksBefore(@Param("blockerId") Long blockerId, @Param("cursor") Long cursor, Limit limit);

    // 차단 해제: 내가 한 차단 중 아직 해제하지 않은 것만
    Optional<MemberBlock> findByIdAndBlockerIdAndDeletedAtIsNull(Long id, Long blockerId);
}
