package com.runb.api.modules.course.controller;

import com.runb.api.modules.course.dto.DrawCourseCreateRequest;
import com.runb.api.modules.course.dto.DrawCourseCreateResponse;
import com.runb.api.modules.course.service.GpsCourseService;
import com.runb.api.response.DataResponse;
import com.runb.api.response.StatusCode;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 그리기 코스 API의 카운터
 * 직접 계산/저장은 하지 않고, 요청을 받아 Service에 넘기고 결과를 돌려주기만 함
 * - 그리기 등록 (POST /api/courses/draw)
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/courses/draw")
public class DrawCourseController {

    // 코스 저장 로직을 트랙 등록과 같이 쓰는 Service
    private final GpsCourseService gpsCourseService;

    /**
     * 그리기 등록: 지도에 그린 경로를 새 코스로 등록한다
     * 요청: POST /api/courses/draw (본문: DrawCourseCreateRequest 모양의 JSON)
     * 응답: HTTP 201 + { "code": 201, "message": "Created", "data": DrawCourseCreateResponse }
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DataResponse<DrawCourseCreateResponse> createDrawCourse(
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody DrawCourseCreateRequest request
    ) {
        DrawCourseCreateResponse response = gpsCourseService.createDrawCourse(memberId, request);

        return DataResponse.of(StatusCode.CREATED, response);
    }
}
