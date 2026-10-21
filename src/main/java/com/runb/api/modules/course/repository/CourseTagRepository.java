package com.runb.api.modules.course.repository;

import com.runb.api.modules.course.entity.CourseTag;
import com.runb.api.modules.course.entity.CourseTagId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CourseTagRepository extends JpaRepository<CourseTag, CourseTagId> {
}
