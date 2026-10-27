package com.runb.api.modules.running.dto;

import com.runb.api.modules.running.entity.RunningRecord;
import java.time.OffsetDateTime;

public record RunningStartResponse(
        Long runningRecordId,
        Long crewId,
        OffsetDateTime startedAt,
        // 이 시각까지 종료해야 한다 (시작 + 4시간)
        OffsetDateTime finishDeadlineAt,
        long distanceToStartMeters
) {
    public static RunningStartResponse of(RunningRecord record, OffsetDateTime finishDeadlineAt, double distanceToStartMeters) {
        return new RunningStartResponse(
                record.getId(),
                record.getCrew().getId(),
                record.getStartedAt(),
                finishDeadlineAt,
                Math.round(distanceToStartMeters)
        );
    }
}
