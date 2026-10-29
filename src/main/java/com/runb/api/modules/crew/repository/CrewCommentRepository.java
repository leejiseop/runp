package com.runb.api.modules.crew.repository;

import com.runb.api.modules.crew.entity.CrewComment;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CrewCommentRepository extends JpaRepository<CrewComment, Long> {

    // 커서(댓글 id) 이후 삭제되지 않은 댓글을 작성순으로 조회
    List<CrewComment> findByCrew_IdAndIdGreaterThanAndDeletedAtIsNullOrderByIdAsc(Long crewId, Long cursor, Pageable pageable);

    // 수정·삭제 대상. 이미 삭제한 댓글은 찾지 않는다 (→ 404)
    Optional<CrewComment> findByIdAndCrew_IdAndDeletedAtIsNull(Long commentId, Long crewId);
}
