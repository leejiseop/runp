package com.runb.api.modules.review.dto;

import java.util.List;

/**
 * 내가 쓴 후기 조회(GET /api/members/me/reviews) 응답 양식
 * 무한 스크롤용 cursor 방식 (후기 목록과 같음): 다음 요청에 nextCursor 를 cursor 로 넘긴다
 * totalCount 는 마이페이지의 "내가 쓴 후기 N개" 표시용
 */
public record MyReviewListResponse(
        List<MyReviewResponse> reviews, // 내가 쓴 후기 (최신순)
        boolean hasNext,                // 다음 페이지 존재 여부
        Long nextCursor,                // 다음 요청에 쓸 cursor (마지막 reviewId). hasNext 가 false 면 null
        long totalCount                 // 내가 쓴 후기 전체 수 (삭제한 후기 제외)
) {
}
