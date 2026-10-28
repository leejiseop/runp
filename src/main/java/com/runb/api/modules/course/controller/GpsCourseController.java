package com.runb.api.modules.course.controller;

import com.runb.api.modules.course.dto.CourseCreateRequest;
import com.runb.api.modules.course.dto.CourseCreateResponse;
import com.runb.api.modules.course.dto.CourseSimilarRequest;
import com.runb.api.modules.course.dto.CourseSimilarResponse;
import com.runb.api.modules.course.dto.CourseRecordCreateRequest;
import com.runb.api.modules.course.dto.CourseRecordCreateResponse;
import com.runb.api.modules.course.service.GpsCourseService;
import com.runb.api.response.DataResponse;
import com.runb.api.response.StatusCode;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * GPS 관련 API의 카운터
 * 직접 계산/저장은 하지 않고, 요청을 받아 Service에 넘기고 결과를 돌려주기만 함
 * - 트랙 등록 (POST /api/gps/courses)
 * - 유사 코스 조회 (POST /api/gps/courses/similar)
 * - 기존 코스 완주 기록 (POST /api/gps/courses/{courseId}/records)
 * 나중에 GPS 기록 업로드(POST /api/gps)도 여기에 추가
 */
@RestController // 이 클래스는 API요청을 받는 곳 이라는 표시
@RequiredArgsConstructor
@RequestMapping("/api/gps") // 이 클래스 안의 모든 API 주소 앞에 "/api/gps"가 붙음
public class GpsCourseController {

    // 실제 일을 하는 Service
    private final GpsCourseService gpsCourseService;

    /**
     * 트랙 등록: 직접 뛴 GPS 경로를 새 코스로 등록한다
     * 요청: POST /api/gps/courses (본문: CourseCreateRequest 모양의 JSON)
     * 응답: HTTP 201 + { "code": 201, "message": "Created", "data": CourseCreateResponse}
     */
    @PostMapping("/courses")
    // POST 방식으로 /courses 주소(=/api/gps/courses)에 요청이 오면 이 메서드를 실행
    @ResponseStatus(HttpStatus.CREATED)
    // HTTP 상태를 201로 정함. 본문의 code(StatusCode.CREATED)만으로는 HTTP 상태가 200 그대로라 둘 다 맞춰야 함
    public DataResponse<CourseCreateResponse> createGpsCourse(
            @AuthenticationPrincipal Long memberId,
            // @AuthenticationPrincipal: JWT 필터가 SecurityContext 에 넣어 둔 로그인 회원 ID를 꺼내줌
            @Valid @RequestBody CourseCreateRequest request
            // @RequestBody: 요청 본문의 JSON을 CourseCreateRequest 상자로 옮겨담음
            // @Valid: 그 상자에 붙어 있는 검사 표시를 실행, 하나라도 안맞으면 이 메서드에 들어오기 전에 400 응답으로 거절
    ) {
        // Service에 일을 시키고 결과를 받음
        CourseCreateResponse response = gpsCourseService.createGpsCourse(memberId, request);

        return DataResponse.of(StatusCode.CREATED, response);
    }

    /**
     * 유사 코스 조회: 새 코스를 등록하기 전에 같은 코스가 이미 있는지 확인
     * 요청: POST /api/gps/courses/similar (본문: { "path": [ {latitude, longitude}, ... ] })
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": { "similarCourse": {...} 또는 null } }
     *
     * 조회인데 POST인 이유: 좌표가 최대 2000개라 주소(URL)에 다 담을 수 없어서 본문으로 받음
     * 같은 코스가 없어도 에러가 아니라 정상(200)이고, similarCourse만 null로 감
     */
    @PostMapping("/courses/similar")
    // POST 방식으로 /courses/similar 주소(=/api/gps/courses/similar)에 요청이 오면 이 메서드를 실행
    // 200 OK라서 @ResponseStatus는 붙이지 않음
    public DataResponse<CourseSimilarResponse> findSimilarCourse(
            @Valid @RequestBody CourseSimilarRequest request
    ) {
        CourseSimilarResponse response = gpsCourseService.findSimilarCourse(request);

        return DataResponse.of(response);
    }

    /**
     * 기존 코스 완주 기록: 유사 코스 조회 후 "같은 코스" 옵션을 골랐을 때, 그 코스에 완주 기록을 저장
     * 요청: POST /api/gps/courses/{courseId}/records
     *      (본문: { path, startedAt, endedAt, elapsedSec })
     * 응답: HTTP 201 + { "code": 201, "message": "Created", "data": CourseRecordCreateResponse }
     */
    @PostMapping("/courses/{courseId}/records")
    @ResponseStatus(HttpStatus.CREATED) // 새 기록이 만들어지므로 201, 트랙 등록과 같은 방식
    public DataResponse<CourseRecordCreateResponse> createCourseRecord(
            @AuthenticationPrincipal Long memberId,
            @PathVariable Long courseId,
            // @PathVariable: 주소의 {courseId} 자리의 값을 이 변수에 담아줌
            @Valid @RequestBody CourseRecordCreateRequest request
    ) {
        CourseRecordCreateResponse response = gpsCourseService.createCourseRecord(memberId, courseId, request);

        return DataResponse.of(StatusCode.CREATED, response);
    }
}
