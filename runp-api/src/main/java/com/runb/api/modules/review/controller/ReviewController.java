package com.runb.api.modules.review.controller;

import com.runb.api.modules.review.dto.ReviewCreateRequest;
import com.runb.api.modules.review.dto.ReviewCreateResponse;
import com.runb.api.modules.review.dto.ReviewListResponse;
import com.runb.api.modules.review.dto.ReviewUpdateRequest;
import com.runb.api.modules.review.dto.ReviewUpdateResponse;
import com.runb.api.modules.review.service.ReviewService;
import com.runb.api.response.DataResponse;
import com.runb.api.response.StatusCode;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 후기 API
 * 사진은 이미지 업로드 API(POST /api/images/presigned-url)로 먼저 올리고, 여기에는 imageKey 만 넘긴다
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/reviews")
public class ReviewController {

    private final ReviewService reviewService;

    /**
     * 후기 목록 조회 (인증 불필요)
     * 요청: GET /api/reviews?courseId={courseId}&cursor={cursor}&size={size}
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": ReviewListResponse }
     * 코스 상세의 "최신 후기 3개"는 size=3 으로 호출한다
     */
    @GetMapping
    public DataResponse<ReviewListResponse> getReviews(
            // 비로그인 요청이면 null (SecurityContext 의 principal 이 Long 이 아니므로)
            @AuthenticationPrincipal Long memberId,
            @RequestParam Long courseId,
            @RequestParam(required = false) Long cursor,
            @RequestParam(defaultValue = "10") int size
    ) {
        ReviewListResponse response = reviewService.getReviews(memberId, courseId, cursor, size);
        return DataResponse.of(response);
    }

    /**
     * 후기 작성
     * 요청: POST /api/reviews (본문: ReviewCreateRequest 모양의 JSON)
     * 응답: HTTP 201 + { "code": 201, "message": "Created", "data": ReviewCreateResponse }
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DataResponse<ReviewCreateResponse> createReview(
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody ReviewCreateRequest request
    ) {
        ReviewCreateResponse response = reviewService.createReview(memberId, request);
        return DataResponse.of(StatusCode.CREATED, response);
    }

    /**
     * 후기 수정 (내용, 사진)
     * 요청: PATCH /api/reviews/{reviewId} (본문: ReviewUpdateRequest 모양의 JSON)
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": ReviewUpdateResponse }
     */
    @PatchMapping("/{reviewId}")
    public DataResponse<ReviewUpdateResponse> updateReview(
            @AuthenticationPrincipal Long memberId,
            @PathVariable Long reviewId,
            @Valid @RequestBody ReviewUpdateRequest request
    ) {
        ReviewUpdateResponse response = reviewService.updateReview(memberId, reviewId, request);
        return DataResponse.of(response);
    }

    /**
     * 후기 삭제 (soft delete). "삭제하시겠습니까?" 확인은 클라이언트에서 처리한다
     * 요청: DELETE /api/reviews/{reviewId}
     * 응답: HTTP 204, 본문 없음
     */
    @DeleteMapping("/{reviewId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteReview(@AuthenticationPrincipal Long memberId, @PathVariable Long reviewId) {
        reviewService.deleteReview(memberId, reviewId);
    }
}
