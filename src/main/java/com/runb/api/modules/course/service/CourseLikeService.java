package com.runb.api.modules.course.service;

import com.runb.api.exception.ConflictException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.modules.course.dto.CourseLikeResponse;
import com.runb.api.modules.course.entity.Course;
import com.runb.api.modules.course.entity.CourseLike;
import com.runb.api.modules.course.repository.CourseLikeRepository;
import com.runb.api.modules.course.repository.CourseRepository;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 코스 좋아요 등록·취소 (Controller 가 받은 요청을 여기서 처리함)
 * 로그인한 회원이면 완주하지 않아도 누를 수 있음 (한 코스에 한 번만)
 */
@Service
@RequiredArgsConstructor
public class CourseLikeService {

    private final CourseRepository courseRepository; // 코스 (코스 확인, 좋아요 수 +1/-1)
    private final CourseLikeRepository courseLikeRepository; // 좋아요 (내가 누른 좋아요 찾기, 저장)
    private final MemberRepository memberRepository; // (누가 눌렀는지)

    /**
     * 좋아요 등록
     * 1. 코스와 회원 꺼내기
     * 2. 이미 누른 좋아요가 있으면 409
     * 3. 좋아요 저장 -> 코스 좋아요 수 +1
     * 4. 최신 좋아요 수를 담아 돌려줌
     */
    @Transactional // 1~4를 한 묶음으로 처리 -
    public CourseLikeResponse likeCourse(Long memberId, Long courseId) {
        // 1. 코스와 회원 꺼내기
        Course course = findCourse(courseId);
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new NotFoundException("MEMBER_NOT_FOUND"));

        // 2. 이미 눌렀는지 확인
        if (courseLikeRepository.existsByCourse_IdAndMember_IdAndDeletedAtIsNull(courseId, memberId)) {
            throw new ConflictException("ALREADY_LIKED");
        }

        // 3. 좋아요 저장
        //    하트를 빠르게 두 번 누르면 2번 확인을 둘 다 통과할 수 있음
        //    -> DB 의 "한 회원·한 코스에 좋아요 1개" 규칙(유니크 인덱스)에 걸리면 409 로 바꿔서 돌려줌
        try {
            // saveAndFlush: 저장하고 바로 DB에 보냄 (규칙에 걸리는지 여기서 바로 알 수 있게_
            courseLikeRepository.saveAndFlush(CourseLike.builder()
                    .course(course)
                    .member(member)
                    .build());
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("ALREADY_LIKED");
        }
        // CourseRepository.increaseLikeCount: UPDATE course SET like_count = like_count + 1
        // -> 자바에서 읽고 더하지 않고 DB 에서 바로 더해서, 동시에 눌러도 숫자가 안 틀어짐
        courseRepository.increaseLikeCount(courseId);

        // 4. 응답: 등록했으니 liked = true, 좋아요 수는 +1 된 최신 값
        return CourseLikeResponse.of(courseId, true, courseRepository.findLikeCount(courseId));
    }

    /**
     * 좋아요 취소 (soft delete: 줄을 지우지 않고 deleted_at 에 시간을 찍음)
     * 줄을 지우지 않고 deleted_at 에 취소한 시간을 찍음 (soft delete, 후기 삭제와 같은 방식)
     * 1. 코스 확인 (없거나 삭제됐으면 404)
     * 2. 내가 누른 좋아요 찾기 (없으면 404)
     * 3. 좋아요 취소 -> 코스 좋아요 수 -1
     * 4. 최신 좋아요 수를 담아 돌려줌
     *
     */
    @Transactional
    public CourseLikeResponse unlikeCourse(Long memberId, Long courseId) {
        // 1. 코스 확인
        findCourse(courseId);

        // 2. 내가 누른 좋아요 찾기
        // 회원번호로 찾음
        CourseLike courseLike = courseLikeRepository
                .findByCourse_IdAndMember_IdAndDeletedAtIsNull(courseId, memberId)
                .orElseThrow(() -> new NotFoundException("LIKE_NOT_FOUND"));

        // 3. 취소 시간 찍기 + 코스의 좋아요 수 -1
        // CourseRepository.decreaseLikeCount: UPDATE course SET like_count = like_count - 1 (0 아래로는 안 내려감)
        // -> 실행되기 전에 취소 시간을 먼저 DB 에 보냄
        courseLike.delete();
        courseRepository.decreaseLikeCount(courseId);

        //  4. 응답: 취소했으니 liked = false, 좋아요 수는 -1 된 최신 값
        return CourseLikeResponse.of(courseId, false, courseRepository.findLikeCount(courseId));
    }

    /**
     * 삭제되지 않은 코스. 없으면 404
     */
    private Course findCourse(Long courseId) {
        return courseRepository.findByIdAndDeletedAtIsNull(courseId)
                .orElseThrow(() -> new NotFoundException("COURSE_NOT_FOUND"));
    }
}