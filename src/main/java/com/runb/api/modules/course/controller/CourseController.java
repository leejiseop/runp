package com.runb.api.modules.course.controller;

import com.runb.api.modules.course.dto.CourseDetailResponse;
import com.runb.api.modules.course.dto.CourseListResponse;
import com.runb.api.modules.course.dto.CourseSort;
import com.runb.api.modules.course.service.CourseService;
import com.runb.api.response.DataResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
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

    /**
     * 코스 상세 조회 (비로그인 조회 가능 - SecurityConfig 설정에서 GET /api/courses/* permitAll)
     * 요청: GET /api/courses/{courseId}
     * - 로그인하 사용자면 웹(authInterceptor.js)이 요청에 로그인 토큰(Authorization: Bearer 토큰)을 자동으로 붙여 보냄
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": CourseDetailResponse }
     *
     * memberId: 로그인 토큰에서 꺼낸 회원 번호
     * - 로그인 안 한 사용자: 토큰이 없어서 null
     * liked(내가 좋아요를 눌렀는지), canLiked(내가 완주해서 좋아요를 누를 수 있는지)
     *  - "내가"를 알아야 하므로 회원 번호가 있을 때만 확인하고, null 이면 둘 다 false
     *
     * - 없거나 삭제된 코스면 404 (COURSE_NOT_FOUNTD)
     * - courseId 자리에 숫자가 아닌 값이 오면 400
     */
    @GetMapping("/{courseId}")
    public DataResponse<CourseDetailResponse> getCourse(
            @PathVariable Long courseId,
            @AuthenticationPrincipal Long memberId
    ) {
        // 주소에서 코스 번호를, 로그인 토큰에서 회원번호를 꺼내 Service에 넘기고, 받은 결과를 DataREsponse에 담아 돌려줌
        return DataResponse.of(courseService.getCourse(courseId, memberId));

    }
}
