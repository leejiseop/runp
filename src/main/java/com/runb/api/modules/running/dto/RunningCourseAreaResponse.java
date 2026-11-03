package com.runb.api.modules.running.dto;

import com.runb.api.global.dto.CoordinateResponse;
import java.util.List;

/**
 * 모임 러닝 완주 판정 범위 (GET /api/crews/{crewId}/running-records/course-area)
 * 코스 선을 양옆으로 bufferMeters 씩 넓힌 띠. 이 띠 안으로 코스를 80% 이상 지나가야 완주로 인정된다 (CourseMatchService 와 같은 기준)
 * 화면은 지도에 반투명 다각형으로 그린다.
 *
 * @param bufferMeters 코스 선에서 한쪽으로 넓힌 거리 (m)
 * @param areas        띠 다각형 목록 (보통 1개)
 */
public record RunningCourseAreaResponse(
        double bufferMeters,
        List<Area> areas
) {

    /**
     * 다각형 하나
     *
     * @param outer 바깥 테두리 좌표 (처음과 마지막 좌표가 같다)
     * @param holes 안쪽 구멍 테두리들 (순환 코스처럼 띠가 고리 모양이면 가운데가 구멍)
     */
    public record Area(
            List<CoordinateResponse> outer,
            List<List<CoordinateResponse>> holes
    ) {
    }
}
