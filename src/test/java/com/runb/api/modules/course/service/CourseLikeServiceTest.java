package com.runb.api.modules.course.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.runb.api.exception.ConflictException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.global.dto.CoordinateRequest;
import com.runb.api.global.util.GeometryUtils;
import com.runb.api.modules.course.dto.CourseLikeResponse;
import com.runb.api.modules.course.entity.Course;
import com.runb.api.modules.course.entity.CourseType;
import com.runb.api.modules.course.entity.SourceType;
import com.runb.api.modules.course.repository.CourseLikeRepository;
import com.runb.api.modules.course.repository.CourseRepository;
import com.runb.api.modules.location.entity.Location;
import com.runb.api.modules.location.repository.LocationRepository;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.WKTReader;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * 코스 좋아요 등록·취소(CourseLikeService)가 맞는지 확인
 * 테스트 회원 1명, 자치구 1개, 코스 1개를 직접 만들고, 테스트가 끝나면 롤백
 * 완주 기록은 만들지 않음 -> 완주하지 않아도 좋아요를 누를 수 있는지도 같이 확인됨
 */
@SpringBootTest(properties = "aws.cloudfront.domain=cdn.test")
@ActiveProfiles("test") // 일회용 PostGIS 컨테이너 사용 (src/test/resources/application-test.yml)
@Transactional
class CourseLikeServiceTest {

    // 실제 서울 자치구 코드와 겹치지 않게 99로 시작
    private static final String CODE = "99102";

    // 코스 저장에 필요한 경로 (좋아요에는 안 쓰지만 course 테이블 필수 값)
    private static final List<CoordinateRequest> PATH = List.of(
            new CoordinateRequest(34.010, 125.035),
            new CoordinateRequest(34.010, 125.050)
    );

    @Autowired
    private CourseLikeService courseLikeService;    // 테스트 대상
    @Autowired
    private CourseLikeRepository courseLikeRepository;
    @Autowired
    private CourseRepository courseRepository;
    @Autowired
    private MemberRepository memberRepository;
    @Autowired
    private LocationRepository locationRepository;

    private Long memberId;
    private Long courseId;

    @BeforeEach
    void setUp() throws ParseException {
        Member member = memberRepository.save(Member.builder()
                .loginId("course-like-test")
                .password("test")
                .email("course-like-test@test.com")
                .phone("01000000000")
                .build());
        memberId = member.getId();

        MultiPolygon boundary = (MultiPolygon) new WKTReader().read(
                "MULTIPOLYGON(((125.00 34.00, 125.10 34.00, 125.10 34.06, 125.00 34.06, 125.00 34.00)))");
        boundary.setSRID(4326);
        Location gu = locationRepository.save(Location.builder()
                .name("좋아요테스트구")
                .code(CODE)
                .boundary(boundary)
                .build());

        Course course = courseRepository.save(Course.builder()
                .member(member)
                .location(gu)
                .name("좋아요 테스트 코스")
                .thumbnailUrl("https://cdn.test/course/thumb/test.png")
                .sourceType(SourceType.GPS)
                .courseType(CourseType.ONE_WAY)
                .distanceMeters(1386)
                .path(GeometryUtils.toLineString(PATH))
                .startPoint(GeometryUtils.toPoint(PATH.getFirst()))
                .endPoint(GeometryUtils.toPoint(PATH.getLast()))
                .build());
        courseId = course.getId();
    }

    @Test
    void 좋아요_등록하면_liked_true_좋아요수_1() {
        CourseLikeResponse response = courseLikeService.likeCourse(memberId, courseId);

        assertThat(response.liked()).isTrue();
        assertThat(response.likeCount()).isEqualTo(1);
        assertThat(courseLikeRepository.existsByCourse_IdAndMember_IdAndDeletedAtIsNull(courseId, memberId)).isTrue();
    }

    @Test
    void 이미_누른_좋아요를_또_누르면_409() {
        courseLikeService.likeCourse(memberId, courseId);

        assertThatThrownBy(() -> courseLikeService.likeCourse(memberId, courseId))
                .isInstanceOf(ConflictException.class)
                .hasMessage("ALREADY_LIKED");
    }

    @Test
    void 좋아요_취소하면_liked_false_좋아요수_0() {
        courseLikeService.likeCourse(memberId, courseId);

        CourseLikeResponse response = courseLikeService.unlikeCourse(memberId, courseId);

        assertThat(response.liked()).isFalse();
        assertThat(response.likeCount()).isZero();
        // 줄은 남아 있고 deleted_at 만 찍힘 -> "취소하지 않은 좋아요"로는 안 찾아짐
        assertThat(courseLikeRepository.existsByCourse_IdAndMember_IdAndDeletedAtIsNull(courseId, memberId)).isFalse();
    }

    @Test
    void 누르지_않은_좋아요를_취소하면_404() {
        assertThatThrownBy(() -> courseLikeService.unlikeCourse(memberId, courseId))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("LIKE_NOT_FOUND");
    }

    @Test
    void 취소한_뒤_다시_누르면_새_줄을_만들지_않고_되살림() {
        courseLikeService.likeCourse(memberId, courseId);
        Long firstLikeId = courseLikeRepository
                .findByCourse_IdAndMember_IdAndDeletedAtIsNull(courseId, memberId).orElseThrow().getId();
        courseLikeService.unlikeCourse(memberId, courseId);

        CourseLikeResponse response = courseLikeService.likeCourse(memberId, courseId);

        assertThat(response.liked()).isTrue();
        assertThat(response.likeCount()).isEqualTo(1);
        // 처음 만든 줄과 같은 줄이어야 함 (새 줄이 생기지 않음)
        Long restoredLikeId = courseLikeRepository
                .findByCourse_IdAndMember_IdAndDeletedAtIsNull(courseId, memberId).orElseThrow().getId();
        assertThat(restoredLikeId).isEqualTo(firstLikeId);
    }

    @Test
    void 삭제된_코스에_좋아요하면_404() {
        Course course = courseRepository.findById(courseId).orElseThrow();
        course.delete();
        courseRepository.flush();

        assertThatThrownBy(() -> courseLikeService.likeCourse(memberId, courseId))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("COURSE_NOT_FOUND");
    }
}