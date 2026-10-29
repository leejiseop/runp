package com.runb.api.modules.course.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.runb.api.exception.NotFoundException;
import com.runb.api.global.dto.CoordinateRequest;
import com.runb.api.global.dto.CoordinateResponse;
import com.runb.api.global.util.GeometryUtils;
import com.runb.api.modules.course.dto.CourseDetailResponse;
import com.runb.api.modules.course.dto.CourseDetailResponse.TagSummary;
import com.runb.api.modules.course.dto.CourseListResponse;
import com.runb.api.modules.course.dto.CourseSort;
import com.runb.api.modules.course.dto.CourseSummaryResponse;
import com.runb.api.modules.course.entity.Course;
import com.runb.api.modules.course.entity.CourseLike;
import com.runb.api.modules.course.entity.CourseTag;
import com.runb.api.modules.course.entity.CourseType;
import com.runb.api.modules.course.entity.SourceType;
import com.runb.api.modules.course.repository.CourseLikeRepository;
import com.runb.api.modules.course.repository.CourseRepository;
import com.runb.api.modules.course.repository.CourseTagRepository;
import com.runb.api.modules.location.entity.Location;
import com.runb.api.modules.location.repository.LocationRepository;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import com.runb.api.modules.review.entity.Review;
import com.runb.api.modules.review.entity.ReviewTag;
import com.runb.api.modules.review.repository.ReviewRepository;
import com.runb.api.modules.review.repository.ReviewTagRepository;
import com.runb.api.modules.running.entity.CompletionStatus;
import com.runb.api.modules.running.entity.RunningRecord;
import com.runb.api.modules.running.repository.RunningRecordRepository;
import com.runb.api.modules.tag.entity.Tag;
import com.runb.api.modules.tag.entity.TagCategory;
import com.runb.api.modules.tag.repository.TagRepository;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.WKTReader;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * 코스 목록 조회(CourseService.getCourses)의 정렬, 코스 상세 조회(CourseService.getCourse)가 맞는지 확인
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
    @Autowired
    private TagRepository tagRepository;
    @Autowired
    private CourseTagRepository courseTagRepository;
    @Autowired
    private ReviewRepository reviewRepository;
    @Autowired
    private ReviewTagRepository reviewTagRepository;
    @Autowired
    private CourseLikeRepository courseLikeRepository;
    @Autowired
    private RunningRecordRepository runningRecordRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;  // 후기 작성 시각을 테스트에서 직접 정할 때 사용

    private Member member;  // 테스트 회원 (상세 조회 테스트에서도 사용)
    private Location gu;    // 테스트 자치구

    // 등록 순서대로 저장 (아래로 갈수록 course_id가 큼 = 최신)
    //                          좋아요  완주  후기
    private Long riverId;       //  48   120   17
    private Long parkId;        //  90    30   40
    private Long nightRiverId;  //  48    80   17   <- 좋아요·후기가 river와 같음
    private Long forestId;      //  10   120    5   <- 완주가 river와 같음

    @BeforeEach
    void setUp() throws ParseException {
        member = memberRepository.save(Member.builder()
                .loginId("course-sort-test")
                .password("test")
                .email("course-sort-test@test.com")
                .phone("01000000000")
                .build());

        MultiPolygon boundary = (MultiPolygon) new WKTReader().read(
                "MULTIPOLYGON(((125.00 34.00, 125.10 34.00, 125.10 34.06, 125.00 34.06, 125.00 34.00)))");
        boundary.setSRID(4326);
        gu = locationRepository.save(Location.builder()
                .name("정렬테스트구")
                .code(CODE)
                .boundary(boundary)
                .build());

        riverId = saveCourse(member, gu, "한강 코스", 48, 120, 17);
        parkId = saveCourse(member, gu, "공원 코스", 90, 30, 40);
        nightRiverId = saveCourse(member, gu, "한강 야경 코스", 48, 80, 17);
        forestId = saveCourse(member, gu, "숲길 코스", 10, 120, 5);
    }

    // ===== 코스 목록 정렬 =====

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

    // ===== 코스 상세 조회 =====

    @Test
    void 상세조회_경로를_좌표_순서대로_돌려줌() {
        // 출발 → 가운데 → 도착 순서로 저장한 경로 (지도에 선으로 그릴 때 순서가 바뀌면 안 됨)
        List<CoordinateRequest> path = List.of(
                new CoordinateRequest(34.010, 125.035),
                new CoordinateRequest(34.020, 125.040),
                new CoordinateRequest(34.015, 125.050)
        );
        Long courseId = saveCourseWithPath("상세 코스", path);

        CourseDetailResponse response = courseService.getCourse(courseId, null);

        assertThat(response.courseName()).isEqualTo("상세 코스");
        assertThat(response.locationName()).isEqualTo("정렬테스트구");
        assertThat(response.path()).containsExactly(
                new CoordinateResponse(34.010, 125.035),
                new CoordinateResponse(34.020, 125.040),
                new CoordinateResponse(34.015, 125.050)
        );
        assertThat(response.startPoint()).isEqualTo(new CoordinateResponse(34.010, 125.035));
        assertThat(response.endPoint()).isEqualTo(new CoordinateResponse(34.015, 125.050));
    }

    @Test
    void 상세조회_삭제된_코스는_404() {
        Course course = courseRepository.findById(riverId).orElseThrow();
        course.delete();
        courseRepository.flush();

        assertThatThrownBy(() -> courseService.getCourse(riverId, null))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("COURSE_NOT_FOUND");
    }

    @Test
    void 상세조회_태그는_카테고리마다_가장_많이_선택된_것() {
        Course course = courseRepository.findById(riverId).orElseThrow();
        Tag flat = saveTag("테스트평지", TagCategory.TERRAIN);
        Tag hill = saveTag("테스트언덕", TagCategory.TERRAIN);
        Tag urethane = saveTag("테스트우레탄", TagCategory.SURFACE);

        // 코스 생성 때: 평지, 우레탄
        courseTagRepository.save(CourseTag.builder().course(course).tag(flat).build());
        courseTagRepository.save(CourseTag.builder().course(course).tag(urethane).build());
        // 후기 2개: 언덕, 언덕 -> 지형은 언덕(2) > 평지(1)
        saveReviewWithTag(course, hill);
        saveReviewWithTag(course, hill);
        // 삭제된 후기의 태그는 세지 않음 (평지가 2가 되면 안 됨)
        saveReviewWithTag(course, flat).delete();
        reviewRepository.flush();

        List<TagSummary> tags = courseService.getCourse(riverId, null).tags();

        // 화장실·기타는 선택된 태그가 없어서 빠짐
        assertThat(tags).containsExactly(
                new TagSummary(TagCategory.TERRAIN, "지형", hill.getId(), "테스트언덕"),
                new TagSummary(TagCategory.SURFACE, "노면", urethane.getId(), "테스트우레탄")
        );
    }

    @Test
    void 상세조회_태그_개수가_같으면_최근_후기에서_선택된_태그() {
        Course course = courseRepository.findById(riverId).orElseThrow();
        Tag flat = saveTag("테스트평지", TagCategory.TERRAIN);
        Tag hill = saveTag("테스트언덕", TagCategory.TERRAIN);
        Tag downhill = saveTag("테스트내리막", TagCategory.TERRAIN);

        // 지형 태그 3개가 모두 1번씩 선택됨 (개수 동점)
        // 코스 만들 때: 평지 (후기 작성 시각 없음 = 가장 오래된 것으로 봄)
        courseTagRepository.save(CourseTag.builder().course(course).tag(flat).build());
        // 그제 쓴 후기: 언덕 / 어제 쓴 후기: 내리막 (가장 최근)
        Review older = saveReviewWithTag(course, hill);
        Review newer = saveReviewWithTag(course, downhill);
        changeReviewCreatedAt(older, OffsetDateTime.now().minusDays(2));
        changeReviewCreatedAt(newer, OffsetDateTime.now().minusDays(1));

        List<TagSummary> tags = courseService.getCourse(riverId, null).tags();

        // 개수가 같으면 가장 최근 후기에서 선택된 내리막이 대표 태그
        assertThat(tags).containsExactly(
                new TagSummary(TagCategory.TERRAIN, "지형", downhill.getId(), "테스트내리막")
        );
    }

    @Test
    void 상세조회_비로그인이면_liked_canLiked_모두_false() {
        CourseDetailResponse response = courseService.getCourse(riverId, null);

        assertThat(response.liked()).isFalse();
        assertThat(response.canLiked()).isFalse();
    }

    @Test
    void 상세조회_완주하고_좋아요한_회원은_liked_canLiked_모두_true() {
        Course course = courseRepository.findById(riverId).orElseThrow();
        // 완주 인정 기록 1개 + 좋아요 1개
        runningRecordRepository.save(RunningRecord.builder()
                .member(member)
                .course(course)
                .startedAt(OffsetDateTime.now().minusMinutes(30))
                .endedAt(OffsetDateTime.now())
                .elapsedSeconds(1800)
                .distanceMeters(1386)
                .completionStatus(CompletionStatus.COMPLETED)
                .build());
        courseLikeRepository.save(CourseLike.builder().course(course).member(member).build());

        CourseDetailResponse response = courseService.getCourse(riverId, member.getId());

        assertThat(response.liked()).isTrue();
        assertThat(response.canLiked()).isTrue();
    }

    @Test
    void 상세조회_완주하지_않은_회원은_canLiked_false() {
        Course course = courseRepository.findById(riverId).orElseThrow();
        // 중간에 그만둔 기록(완주 불인정)만 있음
        runningRecordRepository.save(RunningRecord.builder()
                .member(member)
                .course(course)
                .startedAt(OffsetDateTime.now().minusMinutes(10))
                .endedAt(OffsetDateTime.now())
                .elapsedSeconds(600)
                .distanceMeters(500)
                .completionStatus(CompletionStatus.INCOMPLETE)
                .build());

        CourseDetailResponse response = courseService.getCourse(riverId, member.getId());

        // 로그인했지만 완주 인정 기록이 없어서 좋아요를 누를 수 없음
        assertThat(response.canLiked()).isFalse();
        assertThat(response.liked()).isFalse();
    }

    // ===== 도우미 메서드 =====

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

    // 받은 경로 그대로 코스를 저장 (상세 조회 경로 순서 확인용)
    private Long saveCourseWithPath(String name, List<CoordinateRequest> path) {
        Course course = Course.builder()
                .member(member)
                .location(gu)
                .name(name)
                .thumbnailUrl("https://cdn.test/course/thumb/test.png")
                .sourceType(SourceType.GPS)
                .courseType(CourseType.ONE_WAY)
                .distanceMeters(1386)
                .path(GeometryUtils.toLineString(path))
                .startPoint(GeometryUtils.toPoint(path.getFirst()))
                .endPoint(GeometryUtils.toPoint(path.getLast()))
                .build();
        return courseRepository.save(course).getId();
    }

    private Tag saveTag(String name, TagCategory category) {
        return tagRepository.save(Tag.builder().name(name).category(category).build());
    }

    // 태그 하나가 달린 후기를 저장
    private Review saveReviewWithTag(Course course, Tag tag) {
        Review review = reviewRepository.save(Review.builder()
                .course(course)
                .member(member)
                .content("테스트 후기")
                .build());
        reviewTagRepository.save(ReviewTag.builder().review(review).tag(tag).build());
        return review;
    }

    // 후기 작성 시각을 직접 바꿈 (자동으로 찍히는 시각은 연달아 저장하면 거의 같아서, 순서를 확실히 정하려고)
    // JPA가 아직 DB에 안 보낸 저장 내용을 먼저 보내고(flush) 나서 바꿔야 덮어써지지 않음
    private void changeReviewCreatedAt(Review review, OffsetDateTime createdAt) {
        reviewRepository.flush();
        jdbcTemplate.update("UPDATE review SET created_at = ? WHERE review_id = ?", createdAt, review.getId());
    }
}