package com.runb.api.modules.tag.dto;

import java.util.List;

/**
 * 태그 목록 조회(GET /api/tags) 응답
 * API 명세처럼 data 안에 "categories" 이름의 목록으로 내려가도록 한 번 감싼다
 */
public record TagListResponse(
        List<TagCategoryResponse> categories
) {
}
