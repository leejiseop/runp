package com.runb.api.modules.running.repository;

import com.runb.api.modules.running.entity.CompletionStatus;
import com.runb.api.modules.running.entity.RunningRecord;
import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface RunningRecordRepository extends JpaRepository<RunningRecord, Long> {

    // 회원의 안 끝난 기록이 있는지 (GPS 코스 기록은 ended_at 이 항상 있어서 걸리지 않는다)
    boolean existsByMember_IdAndEndedAtIsNullAndDeletedAtIsNull(Long memberId);

    // [진행 중 기록 조회] 회원의 안 끝난 기록 (시작 잠금 때문에 정상이면 하나뿐, 혹시 여러 개면 가장 최근 것)
    Optional<RunningRecord> findFirstByMember_IdAndEndedAtIsNullAndDeletedAtIsNullOrderByStartedAtDesc(Long memberId);

    Optional<RunningRecord> findByIdAndDeletedAtIsNull(Long id);

    /**
     * startedBefore 보다 먼저 시작해서 아직 끝나지 않은 기록을 soft delete 한다
     * 한 번에 UPDATE 하므로 엔티티 리스너(updated_at 자동 기록)를 거치지 않아 updated_at 도 직접 넣는다
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE RunningRecord r
               SET r.deletedAt = :now, r.updatedAt = :now
             WHERE r.endedAt IS NULL
               AND r.deletedAt IS NULL
               AND r.startedAt < :startedBefore
            """)
    int softDeleteUnfinishedStartedBefore(
            @Param("startedBefore") OffsetDateTime startedBefore,
            @Param("now") OffsetDateTime now);

    /**
     * [후기 작성용] 이 회원이 이 코스에서 남긴 기록 중 완주 상태가 status 인 것을 잠그고(FOR UPDATE) 가져온다
     * 같은 회원이 같은 코스에 후기를 동시에 작성하면 뒤 요청은 앞 요청이 끝날 때까지 기다리므로,
     * "내 후기 수 < 완주 기록 수" 비교가 동시 요청으로 뚫리지 않는다
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<RunningRecord> findAllByMemberIdAndCourseIdAndCompletionStatusAndDeletedAtIsNull(
            Long memberId, Long courseId, CompletionStatus completionStatus);

    /**
     * [모임 하나만 참여 규칙] 이 회원이 이 코스들에서 시작 시각이 from ~ to(양 끝 포함)인, 완주 상태가 status 인 기록 (삭제 제외)
     * OngoingCrewChecker 가 참가 중인 모임들의 코스·시간대를 한 번에 넘겨 완주 기록을 찾는다 (모임마다 따로 조회하지 않음)
     */
    List<RunningRecord> findByMemberIdAndCourseIdInAndCompletionStatusAndStartedAtBetweenAndDeletedAtIsNull(
            Long memberId, Collection<Long> courseIds, CompletionStatus completionStatus,
            OffsetDateTime from, OffsetDateTime to);

    /**
     * [매너 평가용] 이 회원이 이 코스에서 endedAt 이후에 러닝을 종료한 기록이 있는지
     * 러닝 기록에는 모임 ID가 없어서, "모임 코스 + 모임 시작 시각 이후 종료"를 모임 러닝 종료로 본다
     */
    boolean existsByMemberIdAndCourseIdAndEndedAtGreaterThanEqualAndDeletedAtIsNull(
            Long memberId, Long courseId, OffsetDateTime endedAt);

    /**
     * [내가 달린 코스] 첫 페이지: 끝난(ended_at 있음) 내 기록 중 삭제되지 않은 것을 최근에 끝난 순으로 limit 개
     * - 달리는 중인 모임 기록(ended_at 없음)과 1km 미만이라 저장하지 않은 기록(soft delete)은 빠진다
     * - ID 순이 아니라 ended_at 순인 이유: 기록이 저장된 순서와 달린 순서가 다를 수 있어서 (예: 뛰고 나서 나중에 저장한 GPS 기록)
     *   종료 시각이 같으면 ID 큰 순
     * - 코스 이름·썸네일은 여기서 조인하지 않고, Service 가 이 페이지의 코스 ID 를 모아 한 번에 조회한다
     * - member_id 에는 인덱스(idx_running_record_member)가 있다
     * Service 는 hasNext 를 알기 위해 size + 1 개를 요청한다
     */
    List<RunningRecord> findByMemberIdAndEndedAtIsNotNullAndDeletedAtIsNullOrderByEndedAtDescIdDesc(
            Long memberId, Limit limit);

    /**
     * [내가 달린 코스] 다음 페이지: cursor 기록(이전 응답의 마지막 기록)보다 뒤에 오는 것만
     * 정렬이 (ended_at, id) 두 칸이라 "종료 시각이 더 이르거나, 같으면 ID 가 더 작은" 기록을 가져온다
     * (조건에 OR 가 들어가 메서드 이름 쿼리로는 쓸 수 없어서 JPQL 로 씀)
     */
    @Query("""
            SELECT r FROM RunningRecord r
             WHERE r.member.id = :memberId
               AND r.endedAt IS NOT NULL
               AND r.deletedAt IS NULL
               AND (r.endedAt < :cursorEndedAt OR (r.endedAt = :cursorEndedAt AND r.id < :cursorId))
             ORDER BY r.endedAt DESC, r.id DESC
            """)
    List<RunningRecord> findMyFinishedAfter(
            @Param("memberId") Long memberId,
            @Param("cursorEndedAt") OffsetDateTime cursorEndedAt,
            @Param("cursorId") Long cursorId,
            Limit limit);

    // [내가 달린 코스] cursor 로 받은 기록 (내 기록이어야 다음 페이지 기준으로 쓴다)
    Optional<RunningRecord> findByIdAndMemberId(Long id, Long memberId);

    // 내가 달린 기록 전체 수 (끝난 기록만, 삭제 제외) — 마이페이지 "내가 달린 코스 N개"
    long countByMemberIdAndEndedAtIsNotNullAndDeletedAtIsNull(Long memberId);
}
