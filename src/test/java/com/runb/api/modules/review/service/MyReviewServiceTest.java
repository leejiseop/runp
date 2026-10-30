package com.runb.api.modules.review.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.runb.api.exception.BadRequestException;
import com.runb.api.global.dto.CoordinateRequest;
import com.runb.api.global.util.GeometryUtils;
import com.runb.api.modules.course.entity.Course;
import com.runb.api.modules.course.entity.CourseType;
import com.runb.api.modules.course.entity.SourceType;
import com.runb.api.modules.course.repository.CourseRepository;
import com.runb.api.modules.location.entity.Location;
import com.runb.api.modules.location.repository.LocationRepository;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import com.runb.api.modules.review.dto.MyReviewListResponse;
import com.runb.api.modules.review.dto.MyReviewResponse;
import com.runb.api.modules.review.entity.Review;
import com.runb.api.modules.review.entity.ReviewTag;
import com.runb.api.modules.review.repository.ReviewRepository;
import com.runb.api.modules.review.repository.ReviewTagRepository;
import com.runb.api.modules.tag.dto.TagItemResponse;
import com.runb.api.modules.tag.entity.Tag;
import com.runb.api.modules.tag.entity.TagCategory;
import com.runb.api.modules.tag.repository.TagRepository;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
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
 * 내가 쓴 후기 조회(ReviewService.getMyReviews) 확인
 * 회원 두 명이 후기를 쓰고, 한 사람 것만 최신순으로 코스 이름·태그와 함께 나오는지 본다. 테스트가 끝나면 롤백
 * 자치구 코드는 실제 서울 코드와 겹치지 않게 99로 시작
 */
// generate_statistics: N+1 이 없는지 실행한 SQL 수를 세려고 켠다 (이 테스트 클래스만)
@SpringBootTest(properties = {"aws.cloudfront.domain=cdn.test", "spring.jpa.properties.hibernate.generate_statistics=true"})
@ActiveProfiles("test") // 일회용 PostGIS 컨테이너 사용 (src/test/resources/application-test.yml)
@Transactional
class MyReviewServiceTest {

    private static final List<CoordinateRequest> PATH = List.of(
            new CoordinateRequest(34.010, 125.035),
            new CoordinateRequest(34.010, 125.050)
    );

    @Autowired
    private ReviewService reviewService;
    @Autowired
    private ReviewRepository reviewRepository;
    @Autowired
    private ReviewTagRepository reviewTagRepository;
    @Autowired
    private TagRepository tagRepository;
    @Autowired
    private CourseRepository courseRepository;
    @Autowired
    private MemberRepository memberRepository;
    @Autowired
    private LocationRepository locationRepository;
    @Autowired
    private EntityManager entityManager;

    private Long meId;
    private Long firstId;     // 내가 먼저 쓴 후기 (태그 없음)
    private Long secondId;    // 내가 나중에 쓴 후기 (태그 2개, 사진 있음)
    private Long deletedId;   // 내가 썼다가 지운 후기
    private Long othersId;    // 다른 사람이 쓴 후기
    private Long riverCourseId;

    @BeforeEach
    void setUp() throws ParseException {
        Member me = saveMember("my-review-me");
        Member other = saveMember("my-review-other");

        MultiPolygon boundary = (MultiPolygon) new WKTReader().read(
                "MULTIPOLYGON(((125.00 34.00, 125.10 34.00, 125.10 34.06, 125.00 34.06, 125.00 34.00)))");
        boundary.setSRID(4326);
        Location gu = locationRepository.save(Location.builder()
                .name("내후기테스트구")
                .code("99103")
                .boundary(boundary)
                .build());

        Course park = saveCourse(other, gu, "공원 코스");
        Course river = saveCourse(other, gu, "강변 코스");
        riverCourseId = river.getId();

        meId = me.getId();
        firstId = saveReview(me, park, "처음 쓴 후기", null, false);
        othersId = saveReview(other, park, "남이 쓴 후기", null, false);
        deletedId = saveReview(me, park, "지운 후기", null, true);
        secondId = saveReview(me, river, "두번째 후기", "https://cdn.test/review/a.jpg", false);

        // 기타 태그를 먼저 붙여도 응답은 지형 → 기타 순 (카테고리 순)
        Tag etc = tagRepository.save(Tag.builder().name("야경").category(TagCategory.ETC).build());
        Tag terrain = tagRepository.save(Tag.builder().name("평지").category(TagCategory.TERRAIN).build());
        Review second = reviewRepository.findById(secondId).orElseThrow();
        reviewTagRepository.save(ReviewTag.builder().review(second).tag(etc).build());
        reviewTagRepository.save(ReviewTag.builder().review(second).tag(terrain).build());
    }

    @Test
    void 내가_쓴_후기만_최신순으로_코스_이름_태그와_함께_돌려주고_삭제한_후기는_뺀다() {
        MyReviewListResponse response = reviewService.getMyReviews(meId, null, 10);

        assertThat(response.reviews()).extracting(MyReviewResponse::reviewId)
                .containsExactly(secondId, firstId)
                .doesNotContain(othersId, deletedId);
        assertThat(response.totalCount()).isEqualTo(2);
        assertThat(response.hasNext()).isFalse();
        assertThat(response.nextCursor()).isNull();

        MyReviewResponse second = response.reviews().getFirst();
        assertThat(second.courseId()).isEqualTo(riverCourseId);
        assertThat(second.courseName()).isEqualTo("강변 코스");
        assertThat(second.content()).isEqualTo("두번째 후기");
        assertThat(second.imageUrl()).isEqualTo("https://cdn.test/review/a.jpg");
        assertThat(second.tags()).extracting(TagItemResponse::name).containsExactly("평지", "야경");

        MyReviewResponse first = response.reviews().getLast();
        assertThat(first.courseName()).isEqualTo("공원 코스");
        assertThat(first.tags()).isEmpty();
    }

    @Test
    void 후기와_코스가_많아도_SQL_은_정해진_수만_실행한다_N_플러스_1_없음() {
        // 코스 3개에 후기를 더 써서 내 후기 7개(코스 4곳)로 만든다
        Member me = memberRepository.findById(meId).orElseThrow();
        Location gu = locationRepository.findAll().stream()
                .filter(location -> "99103".equals(location.getCode())).findFirst().orElseThrow();
        for (int i = 1; i <= 3; i++) {
            Course course = saveCourse(me, gu, "추가 코스 " + i);
            saveReview(me, course, "추가 후기 " + i + "-1", null, false);
            saveReview(me, course, "추가 후기 " + i + "-2", null, false);
        }
        // 저장 SQL 이 섞이지 않게 DB 로 보내고, 1차 캐시를 비워 실제 조회처럼 만든 뒤 세기 시작
        entityManager.flush();
        entityManager.clear();
        Statistics statistics = entityManager.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        MyReviewListResponse response = reviewService.getMyReviews(meId, null, 10);

        assertThat(response.reviews()).hasSize(8);
        assertThat(response.reviews()).extracting(MyReviewResponse::courseName).doesNotContainNull();
        // 후기 목록 1 + 코스 이름 1 + 태그 1 + 전체 수 1 (후기·코스 수와 상관없이 4번)
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(4);
    }

    @Test
    void cursor_로_다음_페이지를_가져오고_전체_수는_그대로다() {
        MyReviewListResponse first = reviewService.getMyReviews(meId, null, 1);
        MyReviewListResponse second = reviewService.getMyReviews(meId, first.nextCursor(), 1);

        assertThat(first.reviews()).extracting(MyReviewResponse::reviewId).containsExactly(secondId);
        assertThat(first.hasNext()).isTrue();
        assertThat(first.nextCursor()).isEqualTo(secondId);
        assertThat(first.totalCount()).isEqualTo(2);

        assertThat(second.reviews()).extracting(MyReviewResponse::reviewId).containsExactly(firstId);
        assertThat(second.hasNext()).isFalse();
        assertThat(second.totalCount()).isEqualTo(2);
    }

    @Test
    void 쓴_후기가_없으면_빈_목록과_0() {
        Long newbieId = saveMember("my-review-newbie").getId();

        MyReviewListResponse response = reviewService.getMyReviews(newbieId, null, 10);

        assertThat(response.reviews()).isEmpty();
        assertThat(response.totalCount()).isZero();
        assertThat(response.hasNext()).isFalse();
    }

    @Test
    void size_가_범위를_벗어나면_400() {
        assertThatThrownBy(() -> reviewService.getMyReviews(meId, null, 0))
                .isInstanceOf(BadRequestException.class).hasMessage("INVALID_PAGE_SIZE");
        assertThatThrownBy(() -> reviewService.getMyReviews(meId, null, 21))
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

    private Course saveCourse(Member member, Location location, String name) {
        return courseRepository.save(Course.builder()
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
                .build());
    }

    private Long saveReview(Member member, Course course, String content, String imageUrl, boolean deleted) {
        Review review = Review.builder()
                .member(member)
                .course(course)
                .content(content)
                .imageUrl(imageUrl)
                .build();
        if (deleted) {
            review.delete();
        }
        return reviewRepository.save(review).getId();
    }
}
