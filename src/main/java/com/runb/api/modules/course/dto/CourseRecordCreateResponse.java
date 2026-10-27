package com.runb.api.modules.course.dto;

import com.runb.api.modules.running.entity.CompletionStatus;
import com.runb.api.modules.running.entity.RunningRecord;

/**
 * 기존 코스 완주 기록 저장 성공 시 돌려주는 응답 양식
 * 방금 저장된 러닝 기록의 정보를 담음 (결과 화면에 보여 줄 값들)
 */
public record CourseRecordCreateResponse(
        Long recordId,      // 저장된 러닝 기록 ID
        Long courseId,      // 완주한 코스 ID
        Integer distanceM,  // 서버가 계산한 거리
        Integer elapsedSec, // 일시정지를 뺀 운동 시간 (초)
        Integer avgPaceSec, // 평균 페이스 (초/km)
        CompletionStatus completionStatus,   // 완주 여부 (이 API로 저장되면 항상 COMPLETED)
        Integer completionCount // 이번 완주까지 반영된 코스의 총 완주 수
) {

    /**
     * 저장된 RunningRecord + 갱신된 완주 수 -> 응답 양식으로 옮겨 담기
     * 2개라서 from이 아니라 of
     * Service에서 기록 저장과 완주 수 +1을 마친 직후에 호출
     */
    public static CourseRecordCreateResponse of(RunningRecord record, int completionCount) {
        return new CourseRecordCreateResponse(
                record.getId(),
                record.getCourse().getId(), // 코스 ID만 꺼내서 추가 조회가 생기지 않음
                record.getDistanceMeters(),
                record.getElapsedSeconds(),
                record.getAveragePaceSeconds(),
                record.getCompletionStatus(),
                completionCount
        );
    }
}
