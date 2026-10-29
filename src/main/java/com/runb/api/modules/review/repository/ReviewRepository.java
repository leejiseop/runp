package com.runb.api.modules.review.repository;

import com.runb.api.modules.review.dto.MyReviewResponse;
import com.runb.api.modules.review.entity.Review;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ReviewRepository extends JpaRepository<Review, Long> {

    // 삭제(soft delete)되지 않은 후기 하나
    Optional<Review> findByIdAndDeletedAtIsNull(Long id);

    /**
     * 후기 목록 첫 페이지: 이 코스의 삭제되지 않은 후기를 최신순(reviewId 큰 순)으로 limit 개
     * Service 는 hasNext 를 알기 위해 size + 1 개를 요청한다
     */
    List<Review> findByCourseIdAndDeletedAtIsNullOrderByIdDesc(Long courseId, Limit limit);

    /**
     * 후기 목록 다음 페이지: cursor(이전 응답의 마지막 reviewId)보다 작은 ID 만
     * offset 이 아니라 ID 기준이라 조회 중 새 후기가 추가돼도 중복·누락이 없다
     */
    List<Review> findByCourseIdAndIdLessThanAndDeletedAtIsNullOrderByIdDesc(Long courseId, Long cursor, Limit limit);

    // 이 코스에 내가 쓴 후기 중 삭제하지 않은 것의 수 (작성 가능 횟수 비교용)
    long countByMemberIdAndCourseIdAndDeletedAtIsNull(Long memberId, Long courseId);

    // 다른 후기에서 이미 쓰는 사진인지 (삭제된 후기 포함. image_url unique 제약과 같은 범위)
    boolean existsByImageUrl(String imageUrl);

    /**
     * 내가 쓴 후기 첫 페이지: 삭제되지 않은 내 후기를 최신순(reviewId 큰 순)으로 limit 개
     * 코스 이름도 같은 쿼리에서 가져온다 (후기마다 코스를 따로 조회하는 N+1 방지).
     * 코스 엔티티를 통째로 읽으면 경로(좌표 최대 2000개)까지 읽으므로 필요한 칸만 고른다.
     * member_id 에는 인덱스(idx_review_member)가 있다
     */
    @Query("""
            SELECT new com.runb.api.modules.review.dto.MyReviewResponse(
                r.id, c.id, c.name, r.content, r.imageUrl, r.createdAt)
            FROM Review r
            JOIN r.course c
            WHERE r.member.id = :memberId AND r.deletedAt IS NULL
            ORDER BY r.id DESC
            """)
    List<MyReviewResponse> findMyReviews(@Param("memberId") Long memberId, Limit limit);

    /** 내가 쓴 후기 다음 페이지: cursor(이전 응답의 마지막 reviewId)보다 작은 ID 만 */
    @Query("""
            SELECT new com.runb.api.modules.review.dto.MyReviewResponse(
                r.id, c.id, c.name, r.content, r.imageUrl, r.createdAt)
            FROM Review r
            JOIN r.course c
            WHERE r.member.id = :memberId AND r.deletedAt IS NULL AND r.id < :cursor
            ORDER BY r.id DESC
            """)
    List<MyReviewResponse> findMyReviewsBefore(@Param("memberId") Long memberId, @Param("cursor") Long cursor, Limit limit);

    // 내가 쓴 후기 전체 수 (삭제한 후기 제외) — 마이페이지 "내가 쓴 후기 N개"
    long countByMemberIdAndDeletedAtIsNull(Long memberId);
}
