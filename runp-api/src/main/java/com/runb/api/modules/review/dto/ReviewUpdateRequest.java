package com.runb.api.modules.review.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 후기 수정(PATCH /api/reviews/{reviewId}) 요청 양식
 * 모든 항목이 선택이고, 보낸 것만 바꾼다.
 * 변경 사항이 없는 요청, imageKey 와 deleteImage=true 동시 전달은 Service 에서 400 으로 거절한다
 */
public record ReviewUpdateRequest(

        // 보내면 1~100자, 공백만 있는 내용은 안 됨. 생략(null)하면 기존 내용 유지
        @Size(min = 1, max = 100, message = "후기 내용은 1~100자여야 합니다.")
        @Pattern(regexp = "(?s).*\\S.*", message = "후기 내용은 공백만으로 쓸 수 없습니다.")
        String content,

        // 새 사진의 키. 보내면 기존 사진을 교체
        String imageKey,

        // true 면 기존 사진 삭제. 생략하면 false
        Boolean deleteImage
) {

    public boolean shouldDeleteImage() {
        return Boolean.TRUE.equals(deleteImage);
    }

}
