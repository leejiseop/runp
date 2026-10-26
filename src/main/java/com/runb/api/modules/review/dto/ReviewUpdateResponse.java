package com.runb.api.modules.review.dto;

import com.runb.api.modules.review.entity.Review;
import java.time.OffsetDateTime;

/**
 * 후기 수정 성공 시 돌려주는 응답 양식
 */
public record ReviewUpdateResponse(
        Long reviewId,              // 후기 ID
        String content,             // 수정된 내용
        String imageUrl,            // 수정 후 사진 URL, 없으면 null
        OffsetDateTime updatedAt    // 수정일시
) {

    public static ReviewUpdateResponse from(Review review) {
        return new ReviewUpdateResponse(
                review.getId(),
                review.getContent(),
                review.getImageUrl(),
                review.getUpdatedAt()
        );
    }

}
