package com.runb.api.modules.group.repository;

import com.runb.api.modules.group.entity.GroupComment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface GroupCommentRepository extends JpaRepository<GroupComment, Long> {
}
