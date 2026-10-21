package com.runb.api.modules.course.repository;

import com.runb.api.modules.course.entity.CourseLike;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CourseLikeRepository extends JpaRepository<CourseLike, Long> {
}
