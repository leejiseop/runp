package com.runb.api.modules.crew.repository;

import com.runb.api.modules.crew.entity.CrewComment;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface CrewCommentRepository extends JpaRepository<CrewComment, Long> {

    // 커서(댓글 id) 이후 삭제되지 않은 댓글을 작성순으로 조회
    List<CrewComment> findByCrew_IdAndIdGreaterThanAndDeletedAtIsNullOrderByIdAsc(Long crewId, Long cursor, Pageable pageable);

    // 수정·삭제 대상. 이미 삭제한 댓글은 찾지 않는다 (→ 404)
    Optional<CrewComment> findByIdAndCrew_IdAndDeletedAtIsNull(Long commentId, Long crewId);

    /**
     * [모임 자동 삭제용] 모임의 남은 댓글을 한 번에 soft delete 한다
     * 한 번에 UPDATE 하므로 엔티티 리스너(updated_at 자동 기록)를 거치지 않아 updated_at 도 직접 넣는다
     * flushAutomatically: 같은 트랜잭션의 모임 삭제(변경 감지)를 먼저 DB에 반영한다
     */
    @Modifying(flushAutomatically = true)
    @Query("""
            UPDATE CrewComment c
               SET c.deletedAt = :now, c.updatedAt = :now
             WHERE c.crew.id = :crewId
               AND c.deletedAt IS NULL
            """)
    int softDeleteAllByCrewId(@Param("crewId") Long crewId, @Param("now") OffsetDateTime now);

    // [회원 탈퇴용] softDeleteAllByCrewId 의 여러 모임 버전
    @Modifying(flushAutomatically = true)
    @Query("""
            UPDATE CrewComment c
               SET c.deletedAt = :now, c.updatedAt = :now
             WHERE c.crew.id IN :crewIds
               AND c.deletedAt IS NULL
            """)
    int softDeleteAllByCrewIdIn(@Param("crewIds") Collection<Long> crewIds, @Param("now") OffsetDateTime now);
}
