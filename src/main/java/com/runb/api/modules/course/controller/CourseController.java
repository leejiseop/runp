package com.runb.api.modules.course.controller;

import com.runb.api.modules.course.dto.CourseListResponse;
import com.runb.api.modules.course.dto.CourseSort;
import com.runb.api.modules.course.service.CourseService;
import com.runb.api.response.DataResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 코스 조회 API의 카운터
 * 직접 조회/계산은 하지 않고, 요청을 받아 Service에 넘기고 결과를 돌려주기만 함
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/courses")
public class CourseController {

    private final CourseService courseService;

    /**
     * 코스 목록 조회 (비로그인 조회 가능 - Security 설정에서 permitAll 필요)
     * 요청: GET /api/courses?keyword=한강&locationCode=11650&sort=LIKE&page=0&size=20 (모두 선택)
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": CourseListResponse }
     * - sort에 정의되지 않은 값, page/size에 숫자가 아닌 값이 오면 400
     */
    @GetMapping
    public DataResponse<CourseListResponse> getCourses(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String locationCode,
            @RequestParam(defaultValue = "LATEST") CourseSort sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return DataResponse.of(courseService.getCourses(keyword, locationCode, sort, page, size));
    }
}