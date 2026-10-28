package com.runb.api.modules.review.repository;

import com.runb.api.modules.review.entity.ReviewTag;
import com.runb.api.modules.review.entity.ReviewTagId;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ReviewTagRepository extends JpaRepository<ReviewTag, ReviewTagId> {

    /**
     * 여러 후기에 연결된 태그를 태그 정보까지 한 번에 조회 (후기 목록 응답용)
     * 후기마다 따로 조회하면 후기 수만큼 쿼리가 나가서(N+1) join fetch 로 한 번에 가져온다
     * 삭제된 태그는 뺀다
     */
    @Query("""
            select rt from ReviewTag rt
            join fetch rt.tag t
            where rt.review.id in :reviewIds and t.deletedAt is null
            """)
    List<ReviewTag> findAllWithTagByReviewIdIn(@Param("reviewIds") List<Long> reviewIds);
}
