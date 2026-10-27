package com.runb.api.modules.course.dto;

import com.runb.api.modules.course.entity.Course;
import com.runb.api.modules.course.repository.CourseOverlap;

/**
 * 유사 코스 조회 응답 양식
 * 같은 코스가 있으면 similarCourse에 그 코스 정보를, 없으면 similarCourse를 null로 보냄
 * 예: { "similarCourse": null } → 프론트는 바로 새 코스 등록 화면으로 이동
 */
public record CourseSimilarResponse(
        SimilarCourse similarCourse // 가장 비슷한 코스 1개, 없으면 null
) {

    /**
     * 비슷한 코스 1개의 정보 (응답 안에 들어가는 작은 상자)
     * 프론트가 00구 00코스(5.2km)와 같은 코스인가요? 하고 물어볼 때 쓰는 값들
     */
    public record SimilarCourse(
            Long courseId,  // 비슷한 코스 ID, 같은 코스 선택 시 완주 기록 API에 사용
            String courseName,
            String locationName,
            Integer distanceM,
            Double courseCoverage,  // 코스 중 내가 뛴 비율 (0.0~1.0)
            Double runCoverage  // 내가 뛴 길 중 코스 위였던 비율 (0.0~1.0)
    ){}

    /**
     * 같은 코스를 찾았을 때: 코스 엔티티(이름/자치구/거리) + 판정 숫자(비율 2개)를 합쳐서 담기
     * 코스 정보는 엔티티에서, 비율은 쿼리 결과(CourseOverlap)에서 가져옴
     */
    public static CourseSimilarResponse of(Course course, CourseOverlap overlap) {
        return new CourseSimilarResponse(new SimilarCourse(
                course.getId(),
                course.getName(),
                course.getLocation().getName(),
                course.getDistanceMeters(),
                overlap.getCourseCoverage(),
                overlap.getRunCoverage()
        ));
    }

    /**
     * 같은 코스가 없을 때: similarCourse 칸을 null로 채운 응답
     */
    public static CourseSimilarResponse empty() {
        return new CourseSimilarResponse(null);
    }
}
