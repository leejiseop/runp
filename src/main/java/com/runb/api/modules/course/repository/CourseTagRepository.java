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
     * [코스 상세 조회용] 이 코스에 선택된 태그별 횟수를 세서 대표 태그를 고르기 좋은 순서로 줄 세움
     * 명세: 코스를 만들 때 고른 태그 + 후기에 달린 태그를 합쳐서 가장 많이 선택된 태그를 보여줌
     *
     * 계산 순서:
     * 1. 코스 생성 때 고른 태그(course_tag)와 이 코스 후기에 달린 태그(review_tag)를 한 줄씩 모음
     *    - UNION ALL: 같은 태그가 여러 번 나와도 지우지 않고 그대로 모음 (횟수를 세야 하므로)
     *    - 삭제된 후기의 태그는 뺌
     *    - 후기 태그에는 후기 작성 시각(review.created_at)을 같이 붙여 둠
     *      후기 작성 시각 = [작성 완료]를 눌러 후기가 저장된 시각 (BaseEntity 의 @CreatedDate 로 자동 저장)
     *      코스 생성 태그는 후기가 아니라서 시각 없음 = 가장 오래된 것으로 봄
     * 2. 태그 정보(tag)와 이어서 태그마다 몇 번 나왔는지 셈 (삭제된 태그는 뺌)
     * 3. 아래 순서로 줄 세움
     *    ① 많이 선택된 태그
     *    ② 같으면 가장 최근에 작성된 후기에서 선택된 태그 (요즘 상태를 반영)
     *    -> Service 에서 카테고리마다 맨 앞 태그 하나만 고르면 그게 대표 태그
     *
     * 태그는 코스 생성·후기 작성 때 카테고리마다 최대 1개만 고를 수 있어서(안 골라도 됨),
     * 같은 카테고리에서 개수가 같아도 후기 작성 시각이 서로 달라 ②에서 항상 순서가 정해짐
     *
     * 결과 칸 이름을 큰따옴표로 감싼 이유: PostgreSQL은 따옴표가 없으면 이름을 소문자로 바꿔서
     * CourseTagCount의 getTagId() 등과 이름이 맞지 않게 되기 때문
     */
    @Query(value = """
            -- 태그마다 번호·이름·카테고리와 선택된 횟수를 꺼냄
            SELECT t.tag_id AS "tagId", t.name AS "name", t.category AS "category",
                   COUNT(*) AS "selectedCount"
            FROM (
                -- 5번 코스를 만들 때 고른 태그 (후기가 아니라서 후기 작성 시각 없음 = 가장 오래된 것으로 봄)
                SELECT ct.tag_id, NULL AS reviewed_at
                FROM course_tag ct
                WHERE ct.course_id = :courseId
                -- 위아래 결과를 그대로 이어 붙임 (같은 태그가 여러 번 나와도 지우지 않음, 횟수를 세야 하므로)
                UNION ALL
                -- 5번 코스 후기들의 태그
                -- review_tag 에는 후기 번호·태그 번호만 있고 코스 번호가 없음
                -- -> 코스 번호가 있는 review 를 후기 번호로 이어 붙여(JOIN) 5번 코스 후기만 남김
                -- 후기 작성 시각 = [작성 완료]를 눌러 후기가 저장된 시각 (review.created_at)
                SELECT rt.tag_id, r.created_at AS reviewed_at
                FROM review_tag rt
                JOIN review r ON r.review_id = rt.review_id
                WHERE r.course_id = :courseId
                  -- 삭제된 후기의 태그는 빼기
                  AND r.deleted_at IS NULL
            ) selected
            -- 태그 테이블을 이어 붙여 이름·카테고리를 가져옴 (삭제된 태그는 빼기)
            JOIN tag t ON t.tag_id = selected.tag_id
            WHERE t.deleted_at IS NULL
            -- 같은 태그끼리 묶어서 개수를 셈 (예: 언덕 2, 평지 1, 우레탄 1)
            GROUP BY t.tag_id, t.name, t.category
            -- ① 많이 선택된 순서
            -- ② 같으면 가장 최근에 작성된 후기에서 선택된 태그 먼저
            --    (MAX = 그 태그가 달린 후기 중 가장 최근 작성 시각, 후기가 없는 태그는 NULLS LAST 로 맨 뒤)
            ORDER BY COUNT(*) DESC,
                     MAX(selected.reviewed_at) DESC NULLS LAST
            """, nativeQuery = true)
    List<CourseTagCount> countTagsByCourseId(@Param("courseId") Long courseId);
}
