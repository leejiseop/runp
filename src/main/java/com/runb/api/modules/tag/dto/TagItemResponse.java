package com.runb.api.modules.tag.dto;

import com.runb.api.modules.tag.entity.Tag;
import com.runb.api.modules.tag.entity.TagCategory;

/**
 * 태그 하나 (카테고리 포함) - 후기 목록, 코스 상세에서 같이 사용
 * 예: { "tagId": 12, "category": "TERRAIN", "name": "언덕" }
 */
public record TagItemResponse(
        Long tagId,                 // 태그 ID
        TagCategory category,       // TERRAIN / SURFACE / RESTROOM / ETC
        String name                 // 태그 이름 (기타는 사용자가 입력한 글자)
) {
    public static TagItemResponse from(Tag tag) {
        return new TagItemResponse(tag.getId(), tag.getCategory(), tag.getName());
    }
}