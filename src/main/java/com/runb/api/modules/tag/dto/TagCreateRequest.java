package com.runb.api.modules.tag.dto;

import com.runb.api.global.validation.ValidEnum;
import com.runb.api.modules.tag.entity.TagCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TagCreateRequest(
        // 태그 이름: 필수, 10자 이내 (tag.name 컬럼이 varchar(10))
        @NotBlank(message = "태그 이름을 입력해 주세요.")
        @Size(max = 10, message = "태그 이름은 10자 이하여야 합니다.")
        String name,

        // 태그 분류: 필수, TERRAIN / SURFACE / RESTROOM / ETC 중 하나
        // enum 으로 바로 받으면 잘못된 값이 JSON 파싱 오류로 묻히므로 문자열로 받아 검증한다
        @NotBlank(message = "태그 분류를 선택해 주세요.")
        @ValidEnum(enumClass = TagCategory.class, message = "태그 분류는 TERRAIN, SURFACE, RESTROOM, ETC 중 하나여야 합니다.")
        String category
) {
    // 검증을 통과한 뒤에만 호출되므로 valueOf 가 실패하지 않는다
    public TagCategory tagCategory() {
        return TagCategory.valueOf(category);
    }
}
