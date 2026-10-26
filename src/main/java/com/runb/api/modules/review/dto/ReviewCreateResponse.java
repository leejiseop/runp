package com.runb.api.modules.review.dto;

import com.runb.api.modules.review.entity.Review;
import java.time.OffsetDateTime;

/**
 * 후기 작성 성공 시 돌려주는 응답 양식
 */
public record ReviewCreateResponse(
        Long reviewId,              // 생성된 후기 ID
        Long courseId,              // 코스 ID
        String content,             // 후기 내용
        String imageUrl,            // 사진 URL, 없으면 null
        OffsetDateTime createdAt    // 작성일시
) {

    public static ReviewCreateResponse from(Review review) {
        return new ReviewCreateResponse(
                review.getId(),
                review.getCourse().getId(),
                review.getContent(),
                review.getImageUrl(),
                review.getCreatedAt()
        );
    }

}
