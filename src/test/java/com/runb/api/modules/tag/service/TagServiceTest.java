package com.runb.api.modules.tag.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.runb.api.exception.ConflictException;
import com.runb.api.modules.tag.dto.TagCategoryResponse;
import com.runb.api.modules.tag.dto.TagListResponse;
import com.runb.api.modules.tag.dto.TagResponse;
import com.runb.api.modules.tag.entity.Tag;
import com.runb.api.modules.tag.entity.TagCategory;
import com.runb.api.modules.tag.repository.TagRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TagServiceTest {

    @Mock
    private TagRepository tagRepository;

    @InjectMocks
    private TagService tagService;

    @Test
    @DisplayName("태그 목록은 기타를 뺀 카테고리를 지형 → 노면 → 화장실 순으로 묶어 내려준다")
    void getTags_groupByCategory() {
        given(tagRepository.findAllByCategoryNotAndDeletedAtIsNullOrderByIdAsc(TagCategory.ETC)).willReturn(List.of(
                Tag.builder().id(1L).name("평지").category(TagCategory.TERRAIN).build(),
                Tag.builder().id(2L).name("언덕").category(TagCategory.TERRAIN).build(),
                Tag.builder().id(7L).name("화장실있음").category(TagCategory.RESTROOM).build()
        ));

        TagListResponse response = tagService.getTags();

        assertThat(response.categories()).extracting(TagCategoryResponse::category)
                .containsExactly(TagCategory.TERRAIN, TagCategory.SURFACE, TagCategory.RESTROOM);
        assertThat(response.categories()).extracting(TagCategoryResponse::name)
                .containsExactly("지형", "노면", "화장실");
        assertThat(response.categories().get(0).tags())
                .containsExactly(new TagResponse(1L, "평지"), new TagResponse(2L, "언덕"));
        assertThat(response.categories().get(2).tags())
                .containsExactly(new TagResponse(7L, "화장실있음"));
    }

    @Test
    @DisplayName("태그가 없는 카테고리도 빈 목록으로 내려준다")
    void getTags_emptyCategory() {
        given(tagRepository.findAllByCategoryNotAndDeletedAtIsNullOrderByIdAsc(TagCategory.ETC)).willReturn(List.of());

        TagListResponse response = tagService.getTags();

        assertThat(response.categories()).hasSize(3)
                .allSatisfy(category -> assertThat(category.tags()).isEmpty());
    }

    @Test
    @DisplayName("요청한 분류로 태그를 저장한다")
    void createTag_success() {
        given(tagRepository.findByNameAndCategory("평지에요", TagCategory.TERRAIN)).willReturn(Optional.empty());

        tagService.createTag("  평지에요 ", TagCategory.TERRAIN);

        ArgumentCaptor<Tag> captor = ArgumentCaptor.forClass(Tag.class);
        verify(tagRepository).save(captor.capture());
        assertThat(captor.getValue().getName()).isEqualTo("평지에요");
        assertThat(captor.getValue().getCategory()).isEqualTo(TagCategory.TERRAIN);
    }

    @Test
    @DisplayName("같은 분류에 같은 이름의 태그가 이미 있으면 409")
    void createTag_duplicate() {
        Tag existing = Tag.builder().id(7L).name("평지에요").category(TagCategory.TERRAIN).build();
        given(tagRepository.findByNameAndCategory("평지에요", TagCategory.TERRAIN)).willReturn(Optional.of(existing));

        assertThatThrownBy(() -> tagService.createTag("평지에요", TagCategory.TERRAIN))
                .isInstanceOf(ConflictException.class);
        verify(tagRepository, never()).save(any(Tag.class));
    }
}
