package com.runb.api.modules.running.dto;

import com.runb.api.modules.running.entity.CompletionStatus;
import com.runb.api.modules.running.entity.RunningRecord;
import java.time.OffsetDateTime;

public record RunningFinishResponse(
        // 항상 true (종료하면 거리와 상관없이 저장한다). 예전 프론트가 읽는 필드라 하위 호환으로 남겨 둔다
        boolean saved,
        Long runningRecordId,
        Long crewId,
        OffsetDateTime startedAt,
        OffsetDateTime endedAt,
        Integer elapsedSeconds,
        Integer distanceMeters,
        // 1km 당 초. 거리 0 이면 null
        Integer averagePaceSeconds,
        CompletionStatus completionStatus,
        long distanceToEndMeters
) {
    public static RunningFinishResponse saved(RunningRecord record, Long crewId, double distanceToEndMeters) {
        return new RunningFinishResponse(
                true,
                record.getId(),
                crewId,
                record.getStartedAt(),
                record.getEndedAt(),
                record.getElapsedSeconds(),
                record.getDistanceMeters(),
                record.getAveragePaceSeconds(),
                record.getCompletionStatus(),
                Math.round(distanceToEndMeters)
        );
    }
}
