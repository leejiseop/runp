package com.runb.api.modules.tag.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum TagCategory {
    TERRAIN("지형"),
    SURFACE("노면"),
    RESTROOM("화장실"),
    ETC("기타");

    // 화면에 보여줄 카테고리 이름 (태그 목록 조회 응답의 categories[].name)
    private final String displayName;
}
