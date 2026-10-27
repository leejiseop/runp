package com.runb.api.modules.course.dto;

import org.springframework.data.domain.Sort;

/**
 * 코스 목록 조회(GET /api/courses)의 정렬 기준 (sort 파라미터 값)
 * 정의되지 않은 값이 오면 스프링이 enum으로 못 바꿔서 자동으로 400 처리
 * 정렬 값이 같은 코스끼리는 course_id 내림차순(최신 등록순)으로 한 번 더 정렬
 */
public enum CourseSort {

    COMPLETION("completionCount"),  // 완주 수 많은 순
    LIKE("likeCount"),              // 좋아요 수 많은 순
    REVIEW("reviewCount"),          // 후기 수 많은 순
    LATEST("id");                   // 최신 등록순 (course_id가 클수록 나중에 등록된 코스)

    // 정렬할 Course 엔티티의 필드 이름
    private final String property;

    CourseSort(String property) {
        this.property = property;
    }

    /**
     * 정렬 기준 -> 스프링 Sort (4개 정렬 모두 이 메서드를 씀)
     * - COMPLETION / LIKE / REVIEW: 그 값이 많은 순, 같으면 id 내림차순(최신순)
     * - LATEST: id 내림차순(최신순)만
     * 예: LIKE -> likeCount 내림차순, 같으면 id 내림차순
     */
    public Sort toSort() {
        Sort sort = Sort.by(Sort.Direction.DESC, property);
        if (this == LATEST) {
            return sort;
        }
        return sort.and(Sort.by(Sort.Direction.DESC, "id"));
    }
}