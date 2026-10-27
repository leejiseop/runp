package com.runb.api.modules.course.dto;

import org.springframework.data.domain.Page;

import java.util.List;

public record CourseListResponse (
    List<CourseSummaryResponse> courses, //  코스 목록
    int page,// 현재 페이지 번호 (0부터)
    int size, // 한 페이지당 개수
    long totalElements, // 조건에 맞는 전체 코스 수
    boolean hasNext //다음 페이지가 있는디
) {
    /**
     * DB에서 꺼낸 한 페이지(Page<CourseSummaryResponse>) → 응답
     */
    public static CourseListResponse from(Page<CourseSummaryResponse> page) {
        return new CourseListResponse(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.hasNext()
        );
    }
}
