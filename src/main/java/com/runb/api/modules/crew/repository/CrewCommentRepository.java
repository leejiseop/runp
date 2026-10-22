package com.runb.api.modules.crew.repository;

import com.runb.api.modules.crew.entity.CrewComment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CrewCommentRepository extends JpaRepository<CrewComment, Long> {
}
