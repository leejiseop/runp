package com.runb.api.modules.course.dto;

import com.runb.api.global.dto.CoordinateRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * 기존 코스 완주 기록 (POST /api/gps/courses/{courseId}/records) 요청 양식
 * 유사 코스 조회 후 사용자가 "같은 코스"를 골랐을 때, 방금 뛴 기록을 그 코스의 완주로 저장해달라는 주문서
 * 새 코스를 만드는 대신, 기존 코스에 완주 기록 1개를 저장하고 완주 수 +1
 * 어떤 코스인지는 주소의 {courseId}로 받음
 * 거리는 서버가 경로로 계산하므로 거리도 받지 않음
 */
public record CourseRecordCreateRequest(

        // 내가 뛴 경로 좌표 목록: 필수, 2~2000개 시간 순(서버가 이걸로 완주를 다시 판정함)
        // @Valid: 목록 안의 좌표 하나하나에도 위도/경도 범위 검사를 적용
        @NotNull(message = "경로는 필수입니다.")
        @Size(min = 2, max = 2000, message = "경로 좌표는 2개 이상 2000개 이하여야 합니다.")
        List<@Valid @NotNull CoordinateRequest> path,

        // 러닝 시작 시각: 필수
        @NotNull(message = "시작 시각은 필수입니다.")
        OffsetDateTime startedAt,

        // 러닝 종료 시각: 필수
        @NotNull(message = "종료 시각은 필수입니다.")
        OffsetDateTime endedAt,

        // 일시정지를 뺀 실제 운동 시간(초): 필수, 0 이상
        @NotNull(message = "운동 시간은 필수입니다.")
        @PositiveOrZero(message = "운동 시간은 0 이상이어야 합니다.")
        Integer elapsedSec
) {
}
