package com.runb.api.modules.review.controller;

import com.runb.api.modules.review.dto.MyReviewListResponse;
import com.runb.api.modules.review.service.ReviewService;
import com.runb.api.response.DataResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 내가 쓴 후기 API (access token 필요)
 * GET /api/reviews 는 로그인 없이 열려 있어서(SecurityConfig), 내 것 조회는 /api/members/me 아래에 둔다 (내가 만든 코스와 같음)
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/members/me/reviews")
public class MyReviewController {

    private final ReviewService reviewService;

    /**
     * 내가 쓴 후기 목록 (최신순)
     * 요청: GET /api/members/me/reviews?cursor={cursor}&size={size} (모두 선택)
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": MyReviewListResponse }
     * 실패: HTTP 400 (INVALID_PAGE_SIZE), 401 (토큰 없음)
     */
    @GetMapping
    public DataResponse<MyReviewListResponse> getMyReviews(
            @AuthenticationPrincipal Long memberId,
            @RequestParam(required = false) Long cursor,
            @RequestParam(defaultValue = "10") int size
    ) {
        return DataResponse.of(reviewService.getMyReviews(memberId, cursor, size));
    }
}
