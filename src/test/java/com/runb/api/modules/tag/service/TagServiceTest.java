package com.runb.api.modules.tag.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.runb.api.exception.ConflictException;
import com.runb.api.modules.tag.entity.Tag;
import com.runb.api.modules.tag.entity.TagCategory;
import com.runb.api.modules.tag.repository.TagRepository;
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
