package com.runb.api.modules.course.controller;

import com.runb.api.modules.course.dto.CourseDetailResponse;
import com.runb.api.modules.course.dto.CourseListResponse;
import com.runb.api.modules.course.dto.CourseSort;
import com.runb.api.modules.course.dto.WalkingRouteRequest;
import com.runb.api.modules.course.dto.WalkingRouteResponse;
import com.runb.api.modules.course.service.CourseService;
import com.runb.api.modules.course.service.WalkingRouteService;
import com.runb.api.response.DataResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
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
    private final WalkingRouteService walkingRouteService;

    /**
     * 코스 목록 조회 (비로그인 조회 가능 - Security 설정에서 permitAll 필요)
     * 요청: GET /api/courses?keyword=한강&locationCode=11650&sort=LIKE&page=0&size=20 (모두 선택)
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": CourseListResponse }
     * - sort에 정의되지 않은 값, page/size에 숫자가 아닌 값이 오면 400
     * - memberId: 로그인 토큰에서 꺼낸 회원 번호 (비로그인이면 null -> 카드의 liked 는 모두 false)
     */
    @GetMapping
    public DataResponse<CourseListResponse> getCourses(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String locationCode,
            @RequestParam(defaultValue = "LATEST") CourseSort sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal Long memberId
    ) {
        return DataResponse.of(courseService.getCourses(keyword, locationCode, sort, page, size, memberId));
    }

    /**
     * 보행자 경로 조회: 코스 직접 그리기에서 두 지점 사이의 보행자 경로 (로그인 필요)
     * 서버가 ORS(OpenRouteService) 키로 대신 호출한다 — 브라우저에 ORS 키를 노출하지 않기 위해.
     * 요청: POST /api/courses/ors (본문: { "from": { lat, lng }, "to": { lat, lng } })
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": WalkingRouteResponse }
     * - 400 INVALID_ROUTE_REQUEST: from/to 누락, 위경도 범위 밖
     * - 400 ROUTE_POINT_NOT_FOUND: 출발/도착 근처에 보행자 도로가 없음
     * - 429 ROUTE_RATE_LIMIT_EXCEEDED: 회원별 분당 호출 제한 또는 ORS 호출 한도 초과
     * - 502 ROUTE_FAILED: 그 외 ORS 오류·타임아웃
     */
    @PostMapping("/ors")
    public DataResponse<WalkingRouteResponse> getWalkingRoute(
            @AuthenticationPrincipal Long memberId,
            @RequestBody WalkingRouteRequest request
    ) {
        return DataResponse.of(walkingRouteService.getWalkingRoute(memberId, request));
    }

    /**
     * 코스 상세 조회 (비로그인 조회 가능 - SecurityConfig 설정에서 GET /api/courses/* permitAll)
     * 요청: GET /api/courses/{courseId}
     * - 로그인한 사용자면 웹(authInterceptor.js)이 요청에 로그인 토큰(Authorization: Bearer 토큰)을 자동으로 붙여 보냄
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": CourseDetailResponse }
     *
     * memberId: 로그인 토큰에서 꺼낸 회원 번호
     * - 로그인 안 한 사용자: 토큰이 없어서 null
     * liked(내가 좋아요를 눌렀는지)
     *  - "내가"를 알아야 하므로 회원 번호가 있을 때만 확인하고, null 이면 false
     *
     * - 없거나 삭제된 코스면 404 (COURSE_NOT_FOUND)
     * - courseId 자리에 숫자가 아닌 값이 오면 400
     */
    @GetMapping("/{courseId}")
    public DataResponse<CourseDetailResponse> getCourse(
            @PathVariable Long courseId,
            @AuthenticationPrincipal Long memberId
    ) {
        // 주소에서 코스 번호를, 로그인 토큰에서 회원번호를 꺼내 Service에 넘기고, 받은 결과를 DataResponse에 담아 돌려줌
        return DataResponse.of(courseService.getCourse(courseId, memberId));
    }
}
