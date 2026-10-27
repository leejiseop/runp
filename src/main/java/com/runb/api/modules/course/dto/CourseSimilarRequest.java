package com.runb.api.modules.course.dto;

import com.runb.api.global.dto.CoordinateRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * 유사 코스 조회(POST /api/gps/courses/similar) 요청 양식
 * 새 코스를 등록하기 직전에 이 코스와 같은 코스가 이미 있는지 확인할 때 물어봄
 * 경로만 있으면 판정할 수 있어서 칸은 path 하나뿐
 */
public record CourseSimilarRequest(

        // 내가 뛴 경로 좌표 목록: 필수, 2~2000개 시간 순(트랙 등록과 같은 규칙)
        // @Valid: 목록 안의 좌표 하나하나에도 위도/경도 범위 검사를 적용
        @NotNull(message = "경로는 필수입니다.")
        @Size(min = 2, max = 2000, message = "경로 좌표는 2개 이상 2000개 이하여야 합니다.")
        List<@Valid @NotNull CoordinateRequest> path
) {
}
