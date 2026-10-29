package com.runb.api.modules.course.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.runb.api.exception.BadRequestException;
import com.runb.api.global.dto.CoordinateRequest;
import com.runb.api.global.util.GeometryUtils;
import com.runb.api.modules.course.dto.CourseListResponse;
import com.runb.api.modules.course.dto.CourseSummaryResponse;
import com.runb.api.modules.course.entity.Course;
import com.runb.api.modules.course.entity.CourseType;
import com.runb.api.modules.course.entity.SourceType;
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
 * 내가 만든 코스 조회(CourseService.getMyCourses) 확인
 * 회원 두 명이 코스를 만들고, 한 사람 것만 최신순으로 나오는지 본다. 테스트가 끝나면 롤백
 * 자치구 코드는 실제 서울 코드와 겹치지 않게 99로 시작
 */
@SpringBootTest(properties = "aws.cloudfront.domain=cdn.test")
@ActiveProfiles("test") // 일회용 PostGIS 컨테이너 사용 (src/test/resources/application-test.yml)
@Transactional
class MyCourseServiceTest {

    private static final String CODE = "99102";

    private static final List<CoordinateRequest> PATH = List.of(
            new CoordinateRequest(34.010, 125.035),
            new CoordinateRequest(34.010, 125.050)
    );

    @Autowired
    private CourseService courseService;
    @Autowired
    private CourseRepository courseRepository;
    @Autowired
    private MemberRepository memberRepository;
    @Autowired
    private LocationRepository locationRepository;

    private Long meId;
    private Long myOldId;     // 내가 먼저 만든 코스
    private Long myNewId;     // 내가 나중에 만든 코스
    private Long deletedId;   // 내가 만들었다가 삭제한 코스
    private Long othersId;    // 다른 사람이 만든 코스

    @BeforeEach
    void setUp() throws ParseException {
        Member me = saveMember("my-course-me");
        Member other = saveMember("my-course-other");

        MultiPolygon boundary = (MultiPolygon) new WKTReader().read(
                "MULTIPOLYGON(((125.00 34.00, 125.10 34.00, 125.10 34.06, 125.00 34.06, 125.00 34.00)))");
        boundary.setSRID(4326);
        Location gu = locationRepository.save(Location.builder()
                .name("내코스테스트구")
                .code(CODE)
                .boundary(boundary)
                .build());

        meId = me.getId();
        myOldId = saveCourse(me, gu, "내 첫 코스", false);
        othersId = saveCourse(other, gu, "남의 코스", false);
        deletedId = saveCourse(me, gu, "지운 코스", true);
        myNewId = saveCourse(me, gu, "내 두번째 코스", false);
    }

    @Test
    void 내가_만든_코스만_최신순으로_돌려주고_삭제한_코스는_뺀다() {
        CourseListResponse response = courseService.getMyCourses(meId, 0, 20);

        assertThat(response.courses()).extracting(CourseSummaryResponse::courseId)
                .containsExactly(myNewId, myOldId)
                .doesNotContain(othersId, deletedId);
        assertThat(response.totalElements()).isEqualTo(2);
        assertThat(response.hasNext()).isFalse();
        // 카드에 쓰는 칸 (코스 목록과 같은 모양)
        CourseSummaryResponse first = response.courses().getFirst();
        assertThat(first.courseName()).isEqualTo("내 두번째 코스");
        assertThat(first.locationName()).isEqualTo("내코스테스트구");
        assertThat(first.distanceM()).isEqualTo(1386);
    }

    @Test
    void 페이지를_나눠서_가져온다() {
        CourseListResponse first = courseService.getMyCourses(meId, 0, 1);
        CourseListResponse second = courseService.getMyCourses(meId, 1, 1);

        assertThat(first.courses()).extracting(CourseSummaryResponse::courseId).containsExactly(myNewId);
        assertThat(first.hasNext()).isTrue();
        assertThat(first.totalElements()).isEqualTo(2);
        assertThat(second.courses()).extracting(CourseSummaryResponse::courseId).containsExactly(myOldId);
        assertThat(second.hasNext()).isFalse();
    }

    @Test
    void 만든_코스가_없으면_빈_목록() {
        Long newbieId = saveMember("my-course-newbie").getId();

        CourseListResponse response = courseService.getMyCourses(newbieId, 0, 20);

        assertThat(response.courses()).isEmpty();
        assertThat(response.totalElements()).isZero();
    }

    @Test
    void page_나_size_가_범위를_벗어나면_400() {
        assertThatThrownBy(() -> courseService.getMyCourses(meId, -1, 20))
                .isInstanceOf(BadRequestException.class).hasMessage("INVALID_PAGE");
        assertThatThrownBy(() -> courseService.getMyCourses(meId, 0, 0))
                .isInstanceOf(BadRequestException.class).hasMessage("INVALID_PAGE_SIZE");
        assertThatThrownBy(() -> courseService.getMyCourses(meId, 0, 51))
                .isInstanceOf(BadRequestException.class).hasMessage("INVALID_PAGE_SIZE");
    }

    private Member saveMember(String loginId) {
        return memberRepository.save(Member.builder()
                .loginId(loginId)
                .password("test")
                .email(loginId + "@test.com")
                .phone("01000000000")
                .build());
    }

    private Long saveCourse(Member member, Location location, String name, boolean deleted) {
        Course course = Course.builder()
                .member(member)
                .location(location)
                .name(name)
                .thumbnailUrl("https://cdn.test/course/thumb/test.png")
                .sourceType(SourceType.GPS)
                .courseType(CourseType.ONE_WAY)
                .distanceMeters(1386)
                .path(GeometryUtils.toLineString(PATH))
                .startPoint(GeometryUtils.toPoint(PATH.getFirst()))
                .endPoint(GeometryUtils.toPoint(PATH.getLast()))
                .build();
        if (deleted) {
            course.delete();
        }
        return courseRepository.save(course).getId();
    }
}
