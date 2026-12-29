package com.runb.api.modules.review.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 후기 작성(POST /api/reviews) 요청 양식
 * 태그 ID가 실제로 있는지, 카테고리가 맞는지와 imageKey 검증은 Service 에서 한다
 */
public record ReviewCreateRequest(

        @NotNull(message = "코스 ID는 필수입니다.")
        Long courseId,

        @NotBlank(message = "후기 내용은 필수입니다.")
        @Size(max = 100, message = "후기 내용은 100자 이하여야 합니다.")
        String content,

        // 카테고리당 최대 1개. 선택 항목
        Long terrainTagId,      // 지형
        Long surfaceTagId,      // 노면
        Long restroomTagId,     // 화장실

        // 기타 태그(사용자 입력). 선택 항목
        @Size(max = 10, message = "기타 태그는 10자 이하여야 합니다.")
        String etcTag,

        // presigned URL 발급 API 에서 받은 키 (review/{uuid}.{ext}). 사진이 없으면 생략
        String imageKey
) {
}
