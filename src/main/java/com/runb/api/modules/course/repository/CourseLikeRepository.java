package com.runb.api.modules.course.repository;

import com.runb.api.modules.course.entity.CourseLike;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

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
}
