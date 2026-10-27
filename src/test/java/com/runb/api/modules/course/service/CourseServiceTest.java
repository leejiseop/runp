package com.runb.api.modules.course.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.runb.api.global.dto.CoordinateRequest;
import com.runb.api.global.util.GeometryUtils;
import com.runb.api.modules.course.dto.CourseListResponse;
import com.runb.api.modules.course.dto.CourseSort;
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
 * 코스 목록 조회(CourseService.getCourses)의 정렬이 맞는지 확인
 * 테스트 자치구 1개와 코스 4개를 직접 만들고, 테스트가 끝나면 롤백
 * 자치구 코드는 실제 서울 코드와 겹치지 않게 99로 시작
 */
@SpringBootTest(properties = "aws.cloudfront.domain=cdn.test")
@ActiveProfiles("test") // 일회용 PostGIS 컨테이너 사용 (src/test/resources/application-test.yml)
@Transactional
class CourseServiceTest {

    private static final String CODE = "99101";

    // 코스 저장에 필요한 경로 (정렬에는 안 쓰지만 course 테이블 필수 값)
    private static final List<CoordinateRequest> PATH = List.of(
            new CoordinateRequest(34.010, 125.035),
            new CoordinateRequest(34.010, 125.050)
    );

    @Autowired
    private CourseService courseService;    // 테스트 대상
    @Autowired
    private CourseRepository courseRepository;
    @Autowired
    private MemberRepository memberRepository;
    @Autowired
    private LocationRepository locationRepository;

    // 등록 순서대로 저장 (아래로 갈수록 course_id가 큼 = 최신)
    //                          좋아요  완주  후기
    private Long riverId;       //  48   120   17
    private Long parkId;        //  90    30   40
    private Long nightRiverId;  //  48    80   17   <- 좋아요·후기가 river와 같음
    private Long forestId;      //  10   120    5   <- 완주가 river와 같음

    @BeforeEach
    void setUp() throws ParseException {
        Member member = memberRepository.save(Member.builder()
                .loginId("course-sort-test")
                .password("test")
                .email("course-sort-test@test.com")
                .phone("01000000000")
                .build());

        MultiPolygon boundary = (MultiPolygon) new WKTReader().read(
                "MULTIPOLYGON(((125.00 34.00, 125.10 34.00, 125.10 34.06, 125.00 34.06, 125.00 34.00)))");
        boundary.setSRID(4326);
        Location gu = locationRepository.save(Location.builder()
                .name("정렬테스트구")
                .code(CODE)
                .boundary(boundary)
                .build());

        riverId = saveCourse(member, gu, "한강 코스", 48, 120, 17);
        parkId = saveCourse(member, gu, "공원 코스", 90, 30, 40);
        nightRiverId = saveCourse(member, gu, "한강 야경 코스", 48, 80, 17);
        forestId = saveCourse(member, gu, "숲길 코스", 10, 120, 5);
    }

    @Test
    void 최신순_나중에_등록한_코스가_먼저() {
        assertThat(sortedIds(CourseSort.LATEST))
                .containsExactly(forestId, nightRiverId, parkId, riverId);
    }

    @Test
    void 좋아요순_같으면_최신순() {
        // 90 park > 48 nightRiver = 48 river (나중 등록 nightRiver 먼저) > 10 forest
        assertThat(sortedIds(CourseSort.LIKE))
                .containsExactly(parkId, nightRiverId, riverId, forestId);
    }

    @Test
    void 완주순_같으면_최신순() {
        // 120 forest = 120 river (나중 등록 forest 먼저) > 80 nightRiver > 30 park
        assertThat(sortedIds(CourseSort.COMPLETION))
                .containsExactly(forestId, riverId, nightRiverId, parkId);
    }

    @Test
    void 후기순_같으면_최신순() {
        // 40 park > 17 nightRiver = 17 river (나중 등록 nightRiver 먼저) > 5 forest
        assertThat(sortedIds(CourseSort.REVIEW))
                .containsExactly(parkId, nightRiverId, riverId, forestId);
    }

    // 테스트 자치구의 코스를 정렬해서 ID만 꺼냄
    private List<Long> sortedIds(CourseSort sort) {
        CourseListResponse response = courseService.getCourses(null, CODE, sort, 0, 20);
        return response.courses().stream().map(CourseSummaryResponse::courseId).toList();
    }

    private Long saveCourse(Member member, Location location, String name,
                            int likeCount, int completionCount, int reviewCount) {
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
                .likeCount(likeCount)
                .completionCount(completionCount)
                .reviewCount(reviewCount)
                .build();
        return courseRepository.save(course).getId();
    }
}