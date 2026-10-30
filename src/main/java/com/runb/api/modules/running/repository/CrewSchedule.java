package com.runb.api.modules.running.repository;

import java.time.Instant;

/**
 * 러닝 준비·종료 때 필요한 모임 정보 (RunningCrewScheduleRepository.findSchedule 결과 한 줄)
 * 쿼리의 AS "courseId" → getCourseId(), AS "startAt" → getStartAt(), AS "endLatitude" → getEndLatitude() ...
 */
public interface CrewSchedule {

    Long getCourseId();

    // 약속 시간. native 쿼리는 timestamptz 를 Instant 로 돌려주므로 OffsetDateTime 변환은 서비스에서 한다
    Instant getStartAt();

    // 모임 출발지 (crew.start_point). 준비 화면 지도·반경 표시용
    Double getStartLatitude();

    Double getStartLongitude();

    // 모임 도착지 (crew.end_point). 종료 위치가 도착지 반경 안인지 판정할 때 쓴다
    Double getEndLatitude();

    Double getEndLongitude();

    // 모임 삭제 시각 (삭제 전이면 null). 종료는 삭제된 모임도 받고, 준비 정보는 삭제된 모임이면 404
    Instant getDeletedAt();
}
