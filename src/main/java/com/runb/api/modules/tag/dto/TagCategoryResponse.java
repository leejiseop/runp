package com.runb.api.modules.tag.dto;

import com.runb.api.modules.tag.entity.TagCategory;
import java.util.List;

/**
 * 카테고리 하나와 그 안에서 고를 수 있는 태그들
 * 예: { "category": "TERRAIN", "name": "지형", "tags": [ { "tagId": 1, "name": "평지" }, ... ] }
 */
public record TagCategoryResponse(
        TagCategory category,
        String name,
        List<TagResponse> tags
) {
    public static TagCategoryResponse of(TagCategory category, List<TagResponse> tags) {
        return new TagCategoryResponse(category, category.getDisplayName(), tags);
    }
}
