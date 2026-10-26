package com.runb.api.modules.course.repository;

/**
 * 유사 코스 후보 조회 쿼리(findSimilarCandidates)의 결과 한 줄
 * 인터페이스로 만들어 두면 스프링이 쿼리 결과에서 이름이 같은 칸을 getter로 꺼내 줌
 * (쿼리의 AS "courseId" → getCourseId(), AS "courseCoverage" → getCourseCoverage() ...)
 */
public interface CourseOverlap {

    // 비교한 기존 코스의 ID, 어떤 코스와 비교했나
    Long getCourseId();

    // 코스 중 내가 뛴 비율 (0.0 ~ 1.0)
    // 예: 0.85 = 코스 길이의 85%를 내 경로가 지나감
    Double getCourseCoverage();

    // 내가 뛴 길 중 코스 위를 달린 비율 (0.0 ~ 1.0)
    // 예: 0.5 = 내 경로의 절반만 코스 위였고 나머지는 코스 밖
    Double getRunCoverage();

    // 코스 전체 길이(m), 내가 뛴 거리와 비교해서 "편도만 뛴 왕복" 같은 경우를 걸러낼 때 사용
    Double getCourseLengthM();
}
