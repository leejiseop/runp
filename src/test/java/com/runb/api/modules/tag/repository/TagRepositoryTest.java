package com.runb.api.modules.tag.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.runb.api.modules.tag.entity.Tag;
import com.runb.api.modules.tag.entity.TagCategory;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("test") // 일회용 PostGIS 컨테이너 사용
@Transactional
class TagRepositoryTest {

    @Autowired
    private TagRepository tagRepository;

    @Test
    void 기타와_삭제된_태그를_빼고_ID_순으로_조회한다() {
        Tag hill = tagRepository.save(Tag.builder().name("언덕").category(TagCategory.TERRAIN).build());
        Tag flat = tagRepository.save(Tag.builder().name("평지").category(TagCategory.TERRAIN).build());
        Tag asphalt = tagRepository.save(Tag.builder().name("아스팔트").category(TagCategory.SURFACE).build());
        tagRepository.save(Tag.builder().name("야경맛집").category(TagCategory.ETC).build());
        Tag deleted = tagRepository.save(Tag.builder().name("흙길").category(TagCategory.SURFACE).build());
        deleted.delete();
        tagRepository.flush();

        List<Tag> tags = tagRepository.findAllByCategoryNotAndDeletedAtIsNullOrderByIdAsc(TagCategory.ETC);

        assertThat(tags).extracting(Tag::getId)
                .containsExactly(hill.getId(), flat.getId(), asphalt.getId());
    }
}
