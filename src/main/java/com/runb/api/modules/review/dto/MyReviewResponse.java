package com.runb.api.modules.review.dto;

import com.runb.api.modules.tag.dto.TagItemResponse;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 내가 쓴 후기 한 개 (GET /api/members/me/reviews 응답의 reviews[] 항목)
 * 어느 코스의 후기인지 보여줘야 해서 코스 ID·이름을 함께 내려준다.
 */
public record MyReviewResponse(
        Long reviewId,              // 후기 ID
        Long courseId,              // 후기를 쓴 코스 ID (코스 상세로 이동용)
        String courseName,          // 후기를 쓴 코스 이름
        String content,             // 후기 내용 (전문)
        String imageUrl,            // 사진 URL, 없으면 null
        OffsetDateTime createdAt,   // 작성일시
        List<TagItemResponse> tags  // 작성할 때 고른 태그 (지형 → 노면 → 화장실 → 기타 순). 없으면 빈 목록
) {
}
