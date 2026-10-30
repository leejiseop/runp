package com.runb.api.modules.running.dto;

import com.runb.api.modules.running.entity.CompletionStatus;
import java.time.OffsetDateTime;

/**
 * 내가 달린 코스 한 개 (GET /api/members/me/running-records 응답의 runningRecords[] 항목)
 * 기능 명세: 코스 썸네일, 날짜, 거리, 기록. 어느 코스를 달렸는지 보여줘야 해서 코스 ID·이름·썸네일을 함께 내려준다.
 * 거리·시간·페이스는 코스 값이 아니라 이 기록의 값이다 (일시정지 구간을 뺀 값)
 */
public record MyRunningRecordResponse(
        Long runningRecordId,               // 러닝 기록 ID
        Long courseId,                      // 달린 코스 ID (코스 상세로 이동용)
        String courseName,                  // 달린 코스 이름
        String courseThumbnail,             // 코스 경로 썸네일 이미지 URL
        OffsetDateTime startedAt,           // 러닝 시작 일시 (날짜 표시용)
        Integer distanceMeters,             // 달린 거리 (m)
        Integer elapsedSeconds,             // 일시정지를 뺀 운동 시간 (초)
        Integer averagePaceSeconds,         // 평균 페이스 (1km 당 초)
        CompletionStatus completionStatus   // 완주 여부 (COMPLETED | INCOMPLETE)
) {
}
