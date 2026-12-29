package com.runb.api.modules.running.repository;

import java.time.Instant;

/**
 * 진행 중 기록을 시작한 모임 (RunningCrewScheduleRepository.findCrewOfRecord 결과 한 줄)
 * 쿼리의 AS "crewId" → getCrewId(), AS "startAt" → getStartAt()
 */
public interface RecordCrew {

    Long getCrewId();

    // 약속 시간. native 쿼리는 timestamptz 를 Instant 로 돌려준다
    Instant getStartAt();
}
