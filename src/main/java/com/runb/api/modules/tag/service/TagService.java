package com.runb.api.modules.tag.service;

import com.runb.api.exception.ConflictException;
import com.runb.api.modules.tag.entity.Tag;
import com.runb.api.modules.tag.entity.TagCategory;
import com.runb.api.modules.tag.repository.TagRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TagService {

    private final TagRepository tagRepository;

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
