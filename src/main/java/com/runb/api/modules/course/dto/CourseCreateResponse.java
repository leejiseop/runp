package com.runb.api.modules.course.dto;

import com.runb.api.global.dto.CoordinateResponse;
import com.runb.api.modules.course.entity.Course;
import com.runb.api.modules.course.entity.CourseType;
import com.runb.api.modules.course.entity.SourceType;

/**
 * 트랙 등록 성공 시 돌려주는 응답 양식.
 * 노션 API 명세의 Response Parameters와 1:1로 맞춘다.
 * 저장이 끝난 코스 정보를 프론트에 보낼 상자에 옮겨담기
 */
public record CourseCreateResponse(
        Long courseId,              // 생성된 코스 Id
        Long memberId,              // 코스를 만든 회원 ID
        String courseName,          // 코스명
        SourceType sourceType,      // 생성 방식 (GPS 고정)
        CourseType courseType,      // ONE_WAY / LOOP
        Integer distanceM,          // 저장된 거리(m)
        String locationName,        // 대표 자치구 이름(서버가 판정, 예: 강서구)
        CoordinateResponse startPoint,   // 출발 지점
        CoordinateResponse endPoint,     // 도착 지점
        String photoUrl,            // 코스 사진 URL, 없으면 null
        String courseThumbnail,     // 썸네일 URL
        Integer completionCount,    // 완주 수 (생성 시 0)
        Integer likeCount,          // 좋아요 수 (생성 시 0)
        Integer reviewCount,        // 후기 수 (생성 시 0)
        Long recordId               // 함께 저장된 첫 러닝 기록 ID
) {

    /**
     * 저장된 Course 엔티티 → 응답 양식으로 옮겨 담기.
     * Service에서 코스를 저장한 직후에 호출한다.
     */
    public static CourseCreateResponse from(Course course, Long recordId) {
        return new CourseCreateResponse(
                course.getId(),
                course.getMember().getId(),
                course.getName(),
                course.getSourceType(),
                course.getCourseType(),
                course.getDistanceMeters(),
                course.getLocation().getName(),     // 대표 자치구(첫 번째 구)의 이름
                CoordinateResponse.from(course.getStartPoint()),
                CoordinateResponse.from(course.getEndPoint()),
                course.getPhotoUrl(),
                course.getThumbnailUrl(),
                course.getCompletionCount(),
                course.getLikeCount(),
                course.getReviewCount(),
                recordId
        );
    }

}
