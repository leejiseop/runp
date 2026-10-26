package com.runb.api.modules.tag.repository;

import com.runb.api.modules.tag.entity.Tag;
import com.runb.api.modules.tag.entity.TagCategory;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * 이 이름, 이 종류의 태그가 이미 있는지 DB에게 물어보는 창구
 * 기타 태그를 저장할 때 같은 태그를 중복으로 만들지 않으려고 사용
 */
@Repository
public interface TagRepository extends JpaRepository<Tag, Long> {

    /**
     * 이름과 카테고리로 태그를 찾기 (예: "야경 멋짐", ETC)
     * 기타 태그를 저장할 때 같은 태그가 이미 있으면 새로 만들지 않고 재사용하려고 씀
     * SQL을 직접 안 써도 메서드 이름 규칙(findBy + 필드명 + AND + 필드명)만으로 스프링이 쿼리를 만들어 줌
     */
    Optional<Tag> findByNameAndCategory(String name, TagCategory category);
}
