package com.runb.api.modules.running.repository;

import com.runb.api.modules.running.entity.RunningRecord;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface RunningRecordRepository extends JpaRepository<RunningRecord, Long> {

    // 한 모임에서 회원 1명은 기록 1개 (uk_running_record_crew_member)
    boolean existsByCrew_IdAndMember_IdAndDeletedAtIsNull(Long crewId, Long memberId);

    Optional<RunningRecord> findByCrew_IdAndMember_IdAndDeletedAtIsNull(Long crewId, Long memberId);
}
