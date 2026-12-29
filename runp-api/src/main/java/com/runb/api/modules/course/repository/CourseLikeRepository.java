package com.runb.api.modules.course.repository;

import com.runb.api.modules.course.entity.CourseLike;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CourseLikeRepository extends JpaRepository<CourseLike, Long> {

    /**
     * 이 회원이 이 코스에 좋아요를 눌렀는지 (코스 상세의 liked)
     * 쿼리를 직접 쓰지 않아도 스프링이 메서드 이름을 읽고 쿼리를 만들어 줌
     * - exists: 있으면 true, 없으면 false
     * - Course_Id / Member_Id: 좋아요의 코스 번호·회원 번호가 같은 것 (밑줄 = course 안의 id)
     * - DeletedAtIsNull: 취소하지 않은 좋아요만 (취소하면 줄을 지우지 않고 deleted_at 에 시간을 찍음)
     */
    boolean existsByCourse_IdAndMember_IdAndDeletedAtIsNull(Long courseId, Long memberId);

    /**
     * 이 회원이 이 코스에 누른, 아직 취소하지 않은 좋아요 하나 (좋아요 취소할 때 찾음)
     * 쿼리를 직접 쓰지 않아도 스프링이 메서드 이름을 읽고 쿼리를 만들어 줌
     * - findBy: 하나 찾기 (exists 와 달리 좋아요 자체를 돌려줌 -> 찾아서 취소 시간을 찍어야 해서)
     * - Course_Id / Member_Id: 좋아요의 코스 번호·회원 번호가 같은 것 (밑줄 = course 안의 id)
     * - DeletedAtIsNull: 취소하지 않은 좋아요만
     * 없으면 빈 Optional -> Service 에서 404 (LIKE_NOT_FOUND)
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE) // 찾은 줄을 잠금 -> 취소를 빠르게 두 번 눌러도 좋아요 수가 두 번 빠지지 않음
    Optional<CourseLike> findByCourse_IdAndMember_IdAndDeletedAtIsNull(Long courseId, Long memberId);


    /**
     * 이 회원이 이 코스에 누른 좋아요 줄 (취소한 것 포함, 가장 최근 것 하나) (좋아요 등록할 때 찾음)
     * 취소했던 좋아요를 다시 누르면 새 줄을 만들지 않고 이 줄을 되살리려고 찾음
     * - findFirst ... OrderByIdDesc: 가장 최근 줄 하나
     * - @Lock(PESSIMISTIC_WRITE): 찾은 줄을 잠금 -> 빠르게 두 번 눌러도 좋아요 수가 두 번 오르지 않음
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<CourseLike> findFirstByCourse_IdAndMember_IdOrderByIdDesc(Long courseId, Long memberId);
}
