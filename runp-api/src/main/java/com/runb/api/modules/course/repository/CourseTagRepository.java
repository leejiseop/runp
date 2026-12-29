package com.runb.api.modules.course.repository;

import com.runb.api.modules.course.entity.CourseTag;
import com.runb.api.modules.course.entity.CourseTagId;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface CourseTagRepository extends JpaRepository<CourseTag, CourseTagId> {

    /**
     * [코스 상세 조회용] 이 코스의 태그가 각각 몇 번 선택됐는지 세서, 대표 태그를 고르기 좋은 순서로 돌려줌
     * - 센 대상: 코스를 만들 때 고른 태그 + 이 코스 후기에 달린 태그 (삭제된 후기·태그는 제외)
     * - 순서: 많이 선택된 순 -> 같으면 최근에 작성된 후기의 태그 순 (코스를 만들 때 고른 태그는 가장 오래된 것으로 봄)
     * - Service 의 pickTopTagPerCategory 가 이 순서대로 보면서 카테고리마다 첫 번째 태그를 대표 태그로 고름
     */
    @Query(value = """
            SELECT t.tag_id AS "tagId", t.name AS "name", t.category AS "category",
                   COUNT(*) AS "selectedCount"
            FROM (
                SELECT ct.tag_id, NULL AS reviewed_at
                FROM course_tag ct
                WHERE ct.course_id = :courseId
                UNION ALL
                SELECT rt.tag_id, r.created_at AS reviewed_at
                FROM review_tag rt
                JOIN review r ON r.review_id = rt.review_id
                WHERE r.course_id = :courseId
                  AND r.deleted_at IS NULL
            ) selected
            JOIN tag t ON t.tag_id = selected.tag_id
            WHERE t.deleted_at IS NULL
            GROUP BY t.tag_id, t.name, t.category
            ORDER BY COUNT(*) DESC, MAX(selected.reviewed_at) DESC NULLS LAST
            """, nativeQuery = true)
    List<CourseTagCount> countTagsByCourseId(@Param("courseId") Long courseId);
}
