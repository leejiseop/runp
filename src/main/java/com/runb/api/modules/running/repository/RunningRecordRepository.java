package com.runb.api.modules.running.repository;

import com.runb.api.modules.running.entity.CompletionStatus;
import com.runb.api.modules.running.entity.RunningRecord;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

@Repository
public interface RunningRecordRepository extends JpaRepository<RunningRecord, Long> {

    // 한 모임에서 회원 1명은 기록 1개 (uk_running_record_crew_member)
    boolean existsByCrew_IdAndMember_IdAndDeletedAtIsNull(Long crewId, Long memberId);

    Optional<RunningRecord> findByCrew_IdAndMember_IdAndDeletedAtIsNull(Long crewId, Long memberId);

    /**
     * [후기 작성용] 이 회원이 이 코스에서 남긴 기록 중 완주 상태가 status 인 것을 잠그고(FOR UPDATE) 가져온다
     * 같은 회원이 같은 코스에 후기를 동시에 작성하면 뒤 요청은 앞 요청이 끝날 때까지 기다리므로,
     * "내 후기 수 < 완주 기록 수" 비교가 동시 요청으로 뚫리지 않는다
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<RunningRecord> findAllByMemberIdAndCourseIdAndCompletionStatusAndDeletedAtIsNull(
            Long memberId, Long courseId, CompletionStatus completionStatus);
}
