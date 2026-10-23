package com.runb.api.modules.crew.repository;

import com.runb.api.modules.crew.entity.CrewComment;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CrewCommentRepository extends JpaRepository<CrewComment, Long> {

    // 커서(commentId) 이후 댓글을 작성순으로 조회
    List<CrewComment> findByCrew_IdAndCommentIdGreaterThanOrderByCommentIdAsc(Long crewId, Long cursor, Pageable pageable);

    Optional<CrewComment> findByCommentIdAndCrew_Id(Long commentId, Long crewId);
}
