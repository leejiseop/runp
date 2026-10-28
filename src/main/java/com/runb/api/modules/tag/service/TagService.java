package com.runb.api.modules.tag.service;

import com.runb.api.exception.ConflictException;
import com.runb.api.modules.tag.dto.TagCategoryResponse;
import com.runb.api.modules.tag.dto.TagListResponse;
import com.runb.api.modules.tag.dto.TagResponse;
import com.runb.api.modules.tag.entity.Tag;
import com.runb.api.modules.tag.entity.TagCategory;
import com.runb.api.modules.tag.repository.TagRepository;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TagService {

    private final TagRepository tagRepository;

    /**
     * 태그 목록 조회 (코스 등록·후기 작성에서 카테고리별로 최대 1개 선택)
     * 1. 기타(ETC)를 뺀 태그를 한 번에 ID 순으로 조회
     * 2. 카테고리별로 묶어 enum 순서(지형 → 노면 → 화장실)로 내려줌
     *    태그가 없는 카테고리도 빈 목록으로 내려 화면의 카테고리 칸이 항상 같게 보이도록 함
     * 기타는 사용자 입력이라 목록에 없음
     */
    public TagListResponse getTags() {
        Map<TagCategory, List<TagResponse>> tagsByCategory = tagRepository
                .findAllByCategoryNotAndDeletedAtIsNullOrderByIdAsc(TagCategory.ETC).stream()
                .collect(Collectors.groupingBy(Tag::getCategory,
                        Collectors.mapping(TagResponse::from, Collectors.toList())));

        List<TagCategoryResponse> categories = Arrays.stream(TagCategory.values())
                .filter(category -> category != TagCategory.ETC)
                .map(category -> TagCategoryResponse.of(category, tagsByCategory.getOrDefault(category, List.of())))
                .toList();

        return new TagListResponse(categories);
    }

    /**
     * 같은 분류에 같은 이름의 태그가 이미 있으면 409
     */
    @Transactional
    public void createTag(String tagName, TagCategory category) {
        String name = tagName.strip();
        if (tagRepository.findByNameAndCategory(name, category).isPresent()) {
            throw new ConflictException("이미 존재하는 태그입니다.");
        }
        tagRepository.save(Tag.builder().name(name).category(category).build());
    }
}
