package com.runb.api.modules.running.dto;

import com.runb.api.modules.running.entity.RunningRecord;
import java.time.OffsetDateTime;

public record RunningStartResponse(
        // 종료 요청 경로에 넣어 보낸다 (POST /api/crews/{crewId}/running-records/{runningRecordId}/finish)
        Long runningRecordId,
        Long crewId,
        OffsetDateTime startedAt,
        // 이 시각까지 종료해야 한다 (모임 약속 시간 + 4시간)
        OffsetDateTime finishDeadlineAt,
        long distanceToStartMeters
) {
    public static RunningStartResponse of(RunningRecord record, Long crewId, OffsetDateTime finishDeadlineAt,
                                          double distanceToStartMeters) {
        return new RunningStartResponse(
                record.getId(),
                crewId,
                record.getStartedAt(),
                finishDeadlineAt,
                Math.round(distanceToStartMeters)
        );
    }
}
