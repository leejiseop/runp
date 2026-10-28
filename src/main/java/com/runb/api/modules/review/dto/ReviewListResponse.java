package com.runb.api.modules.review.dto;

import com.runb.api.modules.tag.entity.Tag;
import com.runb.api.modules.tag.entity.TagCategory;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * 후기 목록 조회(GET /api/reviews?courseId=) 응답 양식
 * 무한 스크롤용 cursor 방식: 다음 요청에 nextCursor 를 cursor 로 넘긴다
 */
public record ReviewListResponse(
        List<ReviewItem> reviews,   // 후기 목록 (최신순)
        boolean hasNext,            // 다음 페이지 존재 여부
        Long nextCursor             // 다음 요청에 쓸 cursor (마지막 reviewId). hasNext 가 false 면 null
) {

    public record ReviewItem(
            Long reviewId,              // 후기 ID
            String content,             // 후기 내용 (전문)
            String imageUrl,            // 사진 URL, 없으면 null
            OffsetDateTime createdAt,   // 작성일시
            boolean mine,               // 내가 쓴 후기인지 (수정·삭제 버튼 노출용). 비로그인이면 항상 false
            List<ReviewTagItem> tags    // 작성할 때 고른 태그 (지형 → 노면 → 화장실 → 기타 순). 없으면 빈 목록
    ) {
    }

    public record ReviewTagItem(
            Long tagId,                 // 태그 ID
            TagCategory category,       // TERRAIN / SURFACE / RESTROOM / ETC
            String name                 // 태그 이름 (기타는 사용자가 입력한 글자)
    ) {
        public static ReviewTagItem from(Tag tag) {
            return new ReviewTagItem(tag.getId(), tag.getCategory(), tag.getName());
        }
    }

}
