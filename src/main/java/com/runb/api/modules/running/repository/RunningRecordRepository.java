package com.runb.api.modules.running.repository;

import com.runb.api.modules.running.entity.CompletionStatus;
import com.runb.api.modules.running.entity.RunningRecord;
import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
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
     * [매너 평가용] 이 회원이 이 코스에서 endedAt 이후에 러닝을 종료한 기록이 있는지
     * 러닝 기록에는 모임 ID가 없어서, "모임 코스 + 모임 시작 시각 이후 종료"를 모임 러닝 종료로 본다
     */
    boolean existsByMemberIdAndCourseIdAndEndedAtGreaterThanEqualAndDeletedAtIsNull(
            Long memberId, Long courseId, OffsetDateTime endedAt);


    /**
     * [코스 상세 조회·좋아요용] 이 회원이 이 코스를 완주했는지 = 좋아요를 누를 수 있는지
     * 명세: 해당 코스를 완주한 사람만 좋아요 가능
     * 메서드 이름대로 스프링이 쿼리를 만들어 줌: 회원 + 코스 + 완주 상태(COMPLETED 를 넘김) + 삭제 안 됨 인 기록이 있으면 true
     * (위의 후기 작성용 메서드는 기록을 잠그고(FOR UPDATE) 가져오는 것이라, 있는지만 보는 조회에는 따로 둠)
     */
    boolean existsByMemberIdAndCourseIdAndCompletionStatusAndDeletedAtIsNull(
            Long memberId, Long courseId, CompletionStatus completionStatus);
}
