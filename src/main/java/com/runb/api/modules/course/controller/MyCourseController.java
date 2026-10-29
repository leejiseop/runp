package com.runb.api.modules.course.controller;

import com.runb.api.modules.course.dto.CourseListResponse;
import com.runb.api.modules.course.service.CourseService;
import com.runb.api.response.DataResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 내가 만든 코스 API (access token 필요)
 * /api/courses/me 가 아니라 /api/members/me/courses 인 이유:
 * GET /api/courses/* 는 코스 상세용으로 로그인 없이 열려 있어서(SecurityConfig), /api/courses/me 로 두면 토큰 없이도 호출되고 회원 id 를 알 수 없다.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/members/me/courses")
public class MyCourseController {

    private final CourseService courseService;

    /**
     * 내가 만든 코스 목록 (최신 등록순)
     * 요청: GET /api/members/me/courses?page=0&size=20 (모두 선택)
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": CourseListResponse } — 코스 목록과 같은 모양
     * 실패: HTTP 400 (INVALID_PAGE, INVALID_PAGE_SIZE), 401 (토큰 없음)
     */
    @GetMapping
    public DataResponse<CourseListResponse> getMyCourses(
            @AuthenticationPrincipal Long memberId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return DataResponse.of(courseService.getMyCourses(memberId, page, size));
    }
}
