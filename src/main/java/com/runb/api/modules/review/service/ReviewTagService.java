package com.runb.api.modules.review.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.modules.review.dto.ReviewCreateRequest;
import com.runb.api.modules.review.dto.ReviewListResponse.ReviewTagItem;
import com.runb.api.modules.review.entity.Review;
import com.runb.api.modules.review.entity.ReviewTag;
import com.runb.api.modules.review.repository.ReviewTagRepository;
import com.runb.api.modules.tag.entity.Tag;
import com.runb.api.modules.tag.entity.TagCategory;
import com.runb.api.modules.tag.repository.TagRepository;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 후기에 태그를 연결하고, 후기 목록에 보여줄 태그를 조회한다. 연결한 태그는 코스 상세의 카테고리별 태그 집계에도 쓰인다
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReviewTagService {

    private final ReviewTagRepository reviewTagRepository;
    private final TagRepository tagRepository;

    /**
     * 태그 3종(ID로 받음) + 기타 태그(글자로 받음)를 후기에 연결
     * 선택 항목이라 보낸 것만 연결. 후기가 저장돼서 ID가 생긴 뒤에 호출해야 한다
     */
    @Transactional
    public void saveTags(Review review, ReviewCreateRequest request) {
        linkTagById(review, request.terrainTagId(), TagCategory.TERRAIN);
        linkTagById(review, request.surfaceTagId(), TagCategory.SURFACE);
        linkTagById(review, request.restroomTagId(), TagCategory.RESTROOM);
        linkEtcTag(review, request.etcTag());
    }

    /**
     * 태그 ID로 찾아서 연결
     * 명세: 없는 태그 ID, 카테고리와 맞지 않는 태그 ID(예: 지형 칸에 노면 태그)는 400
     */
    private void linkTagById(Review review, Long tagId, TagCategory expectedCategory) {
        if (tagId == null) {
            return;
        }
        Tag tag = tagRepository.findById(tagId)
                .orElseThrow(() -> new BadRequestException("TAG_NOT_FOUND"));
        if (tag.getCategory() != expectedCategory) {
            throw new BadRequestException("INVALID_TAG_CATEGORY");
        }
        reviewTagRepository.save(ReviewTag.builder().review(review).tag(tag).build());
    }

    /**
     * 후기 목록에 보여줄 태그를 후기 ID별로 묶어서 돌려준다
     * 한 페이지 후기들의 태그를 쿼리 한 번으로 조회하고, 카테고리 순서(지형 → 노면 → 화장실 → 기타)로 정렬
     * 태그가 없는 후기는 Map 에 없다
     */
    public Map<Long, List<ReviewTagItem>> findTagsByReviewId(List<Long> reviewIds) {
        if (reviewIds.isEmpty()) {
            return Map.of();
        }
        return reviewTagRepository.findAllWithTagByReviewIdIn(reviewIds).stream()
                .sorted(Comparator.comparing(reviewTag -> reviewTag.getTag().getCategory()))
                .collect(Collectors.groupingBy(reviewTag -> reviewTag.getId().getReviewId(),
                        Collectors.mapping(reviewTag -> ReviewTagItem.from(reviewTag.getTag()), Collectors.toList())));
    }

    /**
     * 기타 태그는 사용자가 직접 쓴 글자이기 때문에
     * 같은 글자의 기타 태그가 이미 있으면 재사용하고 없으면 새로 만듦 (코스 등록과 같은 규칙)
     */
    private void linkEtcTag(Review review, String etcTag) {
        if (etcTag == null || etcTag.isBlank()) {
            return;
        }
        String name = etcTag.strip();
        Tag tag = tagRepository.findByNameAndCategory(name, TagCategory.ETC)
                .orElseGet(() -> tagRepository.save(
                        Tag.builder().name(name).category(TagCategory.ETC).build()
                ));
        reviewTagRepository.save(ReviewTag.builder().review(review).tag(tag).build());
    }
}
