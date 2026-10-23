package com.runb.api.modules.review.repository;

import com.runb.api.modules.review.entity.ReviewTag;
import com.runb.api.modules.review.entity.ReviewTagId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ReviewTagRepository extends JpaRepository<ReviewTag, ReviewTagId> {
}
