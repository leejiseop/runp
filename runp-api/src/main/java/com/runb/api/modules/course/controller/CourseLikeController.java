package com.runb.api.modules.course.controller;

import com.runb.api.modules.course.dto.CourseLikeResponse;
import com.runb.api.modules.course.service.CourseLikeService;
import com.runb.api.response.DataResponse;
import com.runb.api.response.StatusCode;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 코스 좋아요 등록·취소 (로그인 필요, SecurityConfig 에서 막혀 있어서 비로그인은 401)
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/courses/{courseId}/likes")
public class CourseLikeController {

    private final CourseLikeService courseLikeService;

    /**
     * 좋아요 등록 (POST /api/courses/{courseId}/likes)
     * 웹에서 하트를 누르면 실행됨 -> 실제처리는 Service에 맡김
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DataResponse<CourseLikeResponse> likeCourse(
            @AuthenticationPrincipal Long memberId,
            @PathVariable Long courseId
    ) {
        CourseLikeResponse response = courseLikeService.likeCourse(memberId, courseId);
        return DataResponse.of(StatusCode.CREATED, response);
    }

    /**
     * 좋아요 취소 (DELETE /api/courses/{courseId}/likes)
     * 이미 빨간 하트를 다시 누르면 실행 -> 실제 처리는 Service에 맡김, 결과를 웹에 돌려줌
     * 웹이 하트와 좋아요 수를 바로 바꿀 수 있게 최신 값을 돌려줌
     */
    @DeleteMapping
    public DataResponse<CourseLikeResponse> unlikeCourse(
            @AuthenticationPrincipal Long memberId,
            @PathVariable Long courseId
    ) {
        CourseLikeResponse response = courseLikeService.unlikeCourse(memberId, courseId);
        return DataResponse.of(response);
    }
}