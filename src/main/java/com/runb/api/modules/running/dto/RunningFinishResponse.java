package com.runb.api.modules.running.dto;

import com.runb.api.modules.running.entity.CompletionStatus;
import com.runb.api.modules.running.entity.RunningRecord;
import java.time.OffsetDateTime;

public record RunningFinishResponse(
        // false 면 1km 미만이라 기록을 저장하지 않았다 (runningRecordId, averagePaceSeconds, completionStatus 는 null)
        boolean saved,
        Long runningRecordId,
        Long crewId,
        OffsetDateTime startedAt,
        OffsetDateTime endedAt,
        Integer elapsedSeconds,
        Integer distanceMeters,
        // 1km 당 초
        Integer averagePaceSeconds,
        CompletionStatus completionStatus,
        long distanceToEndMeters
) {
    public static RunningFinishResponse saved(RunningRecord record, double distanceToEndMeters) {
        return new RunningFinishResponse(
                true,
                record.getId(),
                record.getCrew().getId(),
                record.getStartedAt(),
                record.getEndedAt(),
                record.getElapsedSeconds(),
                record.getDistanceMeters(),
                record.getAveragePaceSeconds(),
                record.getCompletionStatus(),
                Math.round(distanceToEndMeters)
        );
    }

    public static RunningFinishResponse notSaved(RunningRecord record, double distanceToEndMeters) {
        return new RunningFinishResponse(
                false,
                null,
                record.getCrew().getId(),
                record.getStartedAt(),
                record.getEndedAt(),
                record.getElapsedSeconds(),
                record.getDistanceMeters(),
                null,
                null,
                Math.round(distanceToEndMeters)
        );
    }
}
