package com.runb.api.modules.course.dto;

import java.time.OffsetDateTime;
import java.time.ZoneId;

/**
 * 코스 목록 조회(GET /api/courses) 응답의 코스 한 개 (코스 카드 한 장)
 * 노션 API 명세의 courses[] 안 항목과 1:1로 맞춤
 * CourseRepository.searchCourses가 DB에서 이 칸들만 골라서 바로 이 상자로 만들어 줌
 */
public record CourseSummaryResponse(
        Long courseId,              // 코스 ID
        String courseName,          // 코스명
        String locationName,        // 코스가 위치한 자치구 이름 (대표 자치구, 예: 서초구)
        Integer distanceM,          // 총 거리 (m)
        Integer likeCount,          // 좋아요 수
        Integer completionCount,    // 완주 수
        Integer reviewCount,        // 후기 수
        String courseThumbnail,     // 경로 썸네일 이미지 URL (코스 등록 때 만든 이미지)
        OffsetDateTime createdAt,   // 코스 등록 일시 (+09:00)
        Boolean liked               // 내가 이 코스에 좋아요를 눌렀는지 (비로그인이면 false)
) {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    /**
     * 상자를 만들 때 등록 일시를 명세 예시(+09:00)처럼 서울 시간으로 맞춘다
     */
    public CourseSummaryResponse {
        if (createdAt != null) {
            createdAt = createdAt.atZoneSameInstant(SEOUL).toOffsetDateTime();
        }
    }
}