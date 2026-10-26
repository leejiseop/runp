package com.runb.api.modules.course.dto;

import com.runb.api.modules.course.entity.Course;
import java.time.OffsetDateTime;
import java.time.ZoneId;

/**
 * 코스 목록 조회(GET /api/courses) 응답의 코스 한 개 (코스 카드 한 장)
 * 노션 API 명세의 courses[] 안 항목과 1:1로 맞춘다
 */
public record CourseSummaryResponse(
        Long courseId,              // 코스 ID
        String courseName,          // 코스명
        String locationName,        // 코스가 위치한 자치구 이름 (대표 자치구, 예: 서초구)
        Integer distanceM,          // 총 거리 (m)
        Integer likeCount,          // 좋아요 수
        Integer completionCount,    // 완주 수
        Integer reviewCount,        // 후기 수
        String courseThumbnail,     // 경로 썸네일 이미지 URL
        OffsetDateTime createdAt    // 코스 등록 일시 (+09:00)
) {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    /**
     * Course 엔티티 → 코스 카드 한 장으로 옮겨 담기
     * 등록 일시는 명세 예시(+09:00)처럼 서울 시간으로 맞춘다
     */
    public static CourseSummaryResponse from(Course course) {
        return new CourseSummaryResponse(
                course.getId(),
                course.getName(),
                course.getLocation().getName(),
                course.getDistanceMeters(),
                course.getLikeCount(),
                course.getCompletionCount(),
                course.getReviewCount(),
                course.getThumbnailUrl(),
                course.getCreatedAt() == null ? null
                        : course.getCreatedAt().atZoneSameInstant(SEOUL).toOffsetDateTime()
        );
    }
}