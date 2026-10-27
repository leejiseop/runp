package com.runb.api.modules.running.dto;

import com.runb.api.modules.running.entity.CompletionStatus;
import com.runb.api.modules.running.entity.RunningRecord;
import java.time.OffsetDateTime;

public record RunningFinishResponse(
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
    public static RunningFinishResponse of(RunningRecord record, double distanceToEndMeters) {
        return new RunningFinishResponse(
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
}
