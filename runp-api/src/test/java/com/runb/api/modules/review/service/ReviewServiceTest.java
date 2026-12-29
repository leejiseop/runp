package com.runb.api.modules.review.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.ConflictException;
import com.runb.api.exception.ForbiddenException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.global.dto.CoordinateRequest;
import com.runb.api.global.util.GeometryUtils;
import com.runb.api.modules.course.entity.Course;
import com.runb.api.modules.course.entity.CourseType;
import com.runb.api.modules.course.entity.SourceType;
import com.runb.api.modules.course.repository.CourseRepository;
import com.runb.api.modules.image.service.ImageDeleteService;
import com.runb.api.modules.image.service.ImageKeyValidator;
import com.runb.api.modules.image.type.ImagePurpose;
import com.runb.api.modules.location.entity.Location;
import com.runb.api.modules.location.repository.LocationRepository;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import com.runb.api.modules.review.dto.ReviewCreateRequest;
import com.runb.api.modules.review.dto.ReviewCreateResponse;
import com.runb.api.modules.review.dto.ReviewListResponse;
import com.runb.api.modules.review.dto.ReviewUpdateRequest;
import com.runb.api.modules.review.dto.ReviewUpdateResponse;
import com.runb.api.modules.review.entity.Review;
import com.runb.api.modules.review.repository.ReviewRepository;
import com.runb.api.modules.review.repository.ReviewTagRepository;
import com.runb.api.modules.running.entity.CompletionStatus;
import com.runb.api.modules.running.entity.RunningRecord;
import com.runb.api.modules.running.repository.RunningRecordRepository;
import com.runb.api.modules.tag.dto.TagItemResponse;
import com.runb.api.modules.tag.entity.Tag;
import com.runb.api.modules.tag.entity.TagCategory;
import com.runb.api.modules.tag.repository.TagRepository;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.WKTReader;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

/**
 * ReviewService(후기 목록·작성·수정·삭제)가 실제 DB에서 잘 동작하는지 확인
 *
 * 테스트 데이터(회원, 자치구, 코스, 완주 기록, 태그)는 @BeforeEach에서 직접 만들고,
 * @Transactional 덕분에 테스트가 끝나면 전부 롤백된다.
 * S3를 보는 imageKey 검증과 사진 삭제는 mock 으로 바꾼다.
 */
@SpringBootTest(properties = "aws.cloudfront.domain=cdn.test")
@ActiveProfiles("test") // 일회용 PostGIS 컨테이너 사용 (src/test/resources/application-test.yml)
@Transactional
class ReviewServiceTest {

    private static final String BOUNDARY =
            "MULTIPOLYGON(((125.00 34.00, 125.06 34.00, 125.06 34.02, 125.00 34.02, 125.00 34.00)))";
    private static final String IMAGE_KEY = "review/6f1c2a9e-3b7d-4c1e-9a52-0d8e4f7b1c33.jpg";
    private static final String OTHER_IMAGE_KEY = "review/0a9b8c7d-1e2f-4a3b-8c4d-5e6f7a8b9c0d.jpg";
    // DB에는 키가 아니라 CDN 주소로 저장된다
    private static final String IMAGE_URL = "https://cdn.test/" + IMAGE_KEY;
    private static final String OTHER_IMAGE_URL = "https://cdn.test/" + OTHER_IMAGE_KEY;

    @Autowired
    private ReviewService reviewService;    // 테스트 대상
    @Autowired
    private ReviewRepository reviewRepository;
    @Autowired
    private ReviewTagRepository reviewTagRepository;
    @Autowired
    private CourseRepository courseRepository;
    @Autowired
    private MemberRepository memberRepository;
    @Autowired
    private LocationRepository locationRepository;
    @Autowired
    private RunningRecordRepository runningRecordRepository;
    @Autowired
    private TagRepository tagRepository;
    @Autowired
    private EntityManager entityManager;

    @MockitoBean
    private ImageKeyValidator imageKeyValidator;
    @MockitoBean
    private ImageDeleteService imageDeleteService;

    private Member member;          // 후기를 쓰는 회원 (완주 기록 1개)
    private Member otherMember;     // 다른 회원 (완주 기록 없음)
    private Course course;
    private Long terrainTagId;
    private Long surfaceTagId;

    @BeforeEach
    void setUp() throws ParseException {
        member = saveMember("review-test");
        otherMember = saveMember("review-other");

        Location location = locationRepository.save(Location.builder()
                .name("테스트구").code("99003")
                .boundary((MultiPolygon) new WKTReader().read(BOUNDARY)).build());

        List<CoordinateRequest> path = List.of(
                new CoordinateRequest(34.010, 125.035),
                new CoordinateRequest(34.010, 125.045)
        );
        course = courseRepository.save(Course.builder()
                .member(member)
                .location(location)
                .name("후기 테스트 코스")
                .sourceType(SourceType.GPS)
                .courseType(CourseType.ONE_WAY)
                .distanceMeters(920)
                .path(GeometryUtils.toLineString(path))
                .startPoint(GeometryUtils.toPoint(path.getFirst()))
                .endPoint(GeometryUtils.toPoint(path.getLast()))
                .thumbnailUrl("https://cdn.test/course/thumb/test.png")
                .build());

        saveCompletion(member, CompletionStatus.COMPLETED);

        terrainTagId = saveTag("평지", TagCategory.TERRAIN);
        surfaceTagId = saveTag("아스팔트", TagCategory.SURFACE);
    }

    // ===== 작성 =====

    @Test
    void 완주한_코스면_후기가_저장되고_태그와_후기수가_반영된다() {
        long reviewTagCountBefore = reviewTagRepository.count();

        ReviewCreateResponse response = reviewService.createReview(member.getId(), new ReviewCreateRequest(
                course.getId(), "노면이 평평해서 뛰기 좋아요", terrainTagId, surfaceTagId, null, "야경 좋음", IMAGE_KEY));

        assertThat(response.reviewId()).isNotNull();
        assertThat(response.courseId()).isEqualTo(course.getId());
        assertThat(response.content()).isEqualTo("노면이 평평해서 뛰기 좋아요");
        assertThat(response.imageUrl()).isEqualTo(IMAGE_URL);
        assertThat(response.createdAt()).isNotNull();
        verify(imageKeyValidator).validate(ImagePurpose.REVIEW, IMAGE_KEY);
        assertThat(reviewRepository.findById(response.reviewId()).orElseThrow().getImageUrl()).isEqualTo(IMAGE_URL);

        // 지형 + 노면 + 기타 3개 연결
        assertThat(reviewTagRepository.count()).isEqualTo(reviewTagCountBefore + 3);
        assertThat(reloadCourse().getReviewCount()).isEqualTo(1);
    }

    @Test
    void 완주_기록이_없으면_403() {
        assertThatThrownBy(() -> reviewService.createReview(otherMember.getId(), simpleCreateRequest()))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("COURSE_NOT_COMPLETED");
    }

    @Test
    void 완주_불인정_기록만_있으면_403() {
        saveCompletion(otherMember, CompletionStatus.INCOMPLETE);

        assertThatThrownBy(() -> reviewService.createReview(otherMember.getId(), simpleCreateRequest()))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void 완주_횟수만큼_썼으면_409_삭제하면_다시_쓸_수_있다() {
        ReviewCreateResponse first = reviewService.createReview(member.getId(), simpleCreateRequest());

        assertThatThrownBy(() -> reviewService.createReview(member.getId(), simpleCreateRequest()))
                .isInstanceOf(ConflictException.class)
                .hasMessage("REVIEW_LIMIT_EXCEEDED");

        reviewService.deleteReview(member.getId(), first.reviewId());

        assertThat(reviewService.createReview(member.getId(), simpleCreateRequest()).reviewId()).isNotNull();
    }

    @Test
    void 두_번_완주하면_후기를_두_개_쓸_수_있다() {
        saveCompletion(member, CompletionStatus.COMPLETED);

        reviewService.createReview(member.getId(), simpleCreateRequest());
        reviewService.createReview(member.getId(), simpleCreateRequest());

        assertThatThrownBy(() -> reviewService.createReview(member.getId(), simpleCreateRequest()))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void 없는_코스면_404() {
        ReviewCreateRequest request = new ReviewCreateRequest(-1L, "내용", null, null, null, null, null);

        assertThatThrownBy(() -> reviewService.createReview(member.getId(), request))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("COURSE_NOT_FOUND");
    }

    @Test
    void 카테고리와_맞지_않는_태그면_400() {
        // 지형 칸에 노면 태그 ID
        ReviewCreateRequest request = new ReviewCreateRequest(
                course.getId(), "내용", surfaceTagId, null, null, null, null);

        assertThatThrownBy(() -> reviewService.createReview(member.getId(), request))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("INVALID_TAG_CATEGORY");
    }

    @Test
    void 다른_후기에서_쓰는_사진_키면_400() {
        saveCompletion(member, CompletionStatus.COMPLETED);
        reviewService.createReview(member.getId(), createRequestWithImage(IMAGE_KEY));

        assertThatThrownBy(() -> reviewService.createReview(member.getId(), createRequestWithImage(IMAGE_KEY)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("IMAGE_KEY_ALREADY_USED");
    }

    // ===== 목록 =====

    @Test
    void 목록은_최신순_cursor로_나눠서_조회되고_삭제된_후기는_빠진다() {
        Review oldest = saveReview(member, "첫 번째");
        Review deleted = saveReview(otherMember, "삭제된 후기");
        deleted.delete();
        Review middle = saveReview(otherMember, "두 번째");
        Review latest = saveReview(member, "세 번째");

        ReviewListResponse first = reviewService.getReviews(member.getId(), course.getId(), null, 2);

        assertThat(first.reviews()).extracting(ReviewListResponse.ReviewItem::reviewId)
                .containsExactly(latest.getId(), middle.getId());
        assertThat(first.reviews()).extracting(ReviewListResponse.ReviewItem::mine)
                .containsExactly(true, false);
        assertThat(first.hasNext()).isTrue();
        assertThat(first.nextCursor()).isEqualTo(middle.getId());

        ReviewListResponse second = reviewService.getReviews(member.getId(), course.getId(), first.nextCursor(), 2);

        assertThat(second.reviews()).extracting(ReviewListResponse.ReviewItem::reviewId)
                .containsExactly(oldest.getId());
        assertThat(second.hasNext()).isFalse();
        assertThat(second.nextCursor()).isNull();
    }

    @Test
    void 비로그인이면_mine은_항상_false() {
        saveReview(member, "내 후기");

        ReviewListResponse response = reviewService.getReviews(null, course.getId(), null, 10);

        assertThat(response.reviews()).extracting(ReviewListResponse.ReviewItem::mine).containsOnly(false);
    }

    @Test
    void 목록에는_후기마다_고른_태그가_카테고리_순으로_담기고_삭제된_태그는_빠진다() {
        Long restroomTagId = saveTag("있음", TagCategory.RESTROOM);
        ReviewCreateResponse tagged = reviewService.createReview(member.getId(), new ReviewCreateRequest(
                course.getId(), "태그 있는 후기", terrainTagId, surfaceTagId, restroomTagId, "야경 좋음", null));
        Review untagged = saveReview(otherMember, "태그 없는 후기");
        tagRepository.findById(restroomTagId).orElseThrow().delete();

        ReviewListResponse response = reviewService.getReviews(null, course.getId(), null, 10);

        assertThat(response.reviews()).extracting(ReviewListResponse.ReviewItem::reviewId)
                .containsExactly(untagged.getId(), tagged.reviewId());
        assertThat(response.reviews().get(0).tags()).isEmpty();
        assertThat(response.reviews().get(1).tags())
                .extracting(TagItemResponse::category, TagItemResponse::name)
                .containsExactly(
                        tuple(TagCategory.TERRAIN, "평지"),
                        tuple(TagCategory.SURFACE, "아스팔트"),
                        tuple(TagCategory.ETC, "야경 좋음"));
    }

    @Test
    void 목록_size가_1부터_20이_아니면_400() {
        assertThatThrownBy(() -> reviewService.getReviews(null, course.getId(), null, 21))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("INVALID_PAGE_SIZE");
        assertThatThrownBy(() -> reviewService.getReviews(null, course.getId(), null, 0))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void 없는_코스의_목록을_조회하면_404() {
        assertThatThrownBy(() -> reviewService.getReviews(null, -1L, null, 10))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("COURSE_NOT_FOUND");
    }

    // ===== 수정 =====

    @Test
    void 내용을_바꾸고_사진을_지우면_기존_사진을_S3에서_지운다() {
        Review review = saveReview(member, "원래 내용", IMAGE_URL);

        ReviewUpdateResponse response = reviewService.updateReview(member.getId(), review.getId(),
                new ReviewUpdateRequest("저녁에 뛰니까 더 좋아요", null, true));

        assertThat(response.content()).isEqualTo("저녁에 뛰니까 더 좋아요");
        assertThat(response.imageUrl()).isNull();
        assertThat(response.updatedAt()).isNotNull();
        verify(imageDeleteService).deleteAfterCommitByUrl(IMAGE_URL);
    }

    @Test
    void 사진을_교체하면_새_키를_검증하고_기존_사진을_지운다() {
        Review review = saveReview(member, "원래 내용", IMAGE_URL);

        ReviewUpdateResponse response = reviewService.updateReview(member.getId(), review.getId(),
                new ReviewUpdateRequest(null, OTHER_IMAGE_KEY, null));

        assertThat(response.content()).isEqualTo("원래 내용");
        assertThat(response.imageUrl()).isEqualTo(OTHER_IMAGE_URL);
        verify(imageKeyValidator).validate(ImagePurpose.REVIEW, OTHER_IMAGE_KEY);
        // 지우는 건 새 사진이 아니라 기존 사진 (주소 -> 키 변환은 ImageDeleteService 가 한다)
        verify(imageDeleteService).deleteAfterCommitByUrl(IMAGE_URL);
    }

    @Test
    void 같은_사진_키를_다시_보내면_변경_없음() {
        Review review = saveReview(member, "원래 내용", IMAGE_URL);

        assertThatThrownBy(() -> reviewService.updateReview(member.getId(), review.getId(),
                new ReviewUpdateRequest(null, IMAGE_KEY, null)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("NO_CHANGES");
    }

    @Test
    void 내용만_바꾸면_사진은_그대로() {
        Review review = saveReview(member, "원래 내용", IMAGE_URL);

        ReviewUpdateResponse response = reviewService.updateReview(member.getId(), review.getId(),
                new ReviewUpdateRequest("새 내용", null, null));

        assertThat(response.imageUrl()).isEqualTo(IMAGE_URL);
        verify(imageDeleteService, never()).deleteAfterCommitByUrl(any());
    }

    @Test
    void 변경_사항이_없으면_400() {
        Review review = saveReview(member, "원래 내용");

        assertThatThrownBy(() -> reviewService.updateReview(member.getId(), review.getId(),
                new ReviewUpdateRequest(null, null, null)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("NO_CHANGES");
        // 같은 내용, 지울 사진이 없는데 deleteImage=true 도 변경 없음
        assertThatThrownBy(() -> reviewService.updateReview(member.getId(), review.getId(),
                new ReviewUpdateRequest("원래 내용", null, true)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("NO_CHANGES");
    }

    @Test
    void imageKey와_deleteImage를_같이_보내면_400() {
        Review review = saveReview(member, "원래 내용", IMAGE_URL);

        assertThatThrownBy(() -> reviewService.updateReview(member.getId(), review.getId(),
                new ReviewUpdateRequest(null, OTHER_IMAGE_KEY, true)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("IMAGE_KEY_WITH_DELETE_IMAGE");
    }

    @Test
    void 남의_후기를_수정하면_403() {
        Review review = saveReview(otherMember, "남의 후기");

        assertThatThrownBy(() -> reviewService.updateReview(member.getId(), review.getId(),
                new ReviewUpdateRequest("바꿈", null, null)))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("REVIEW_FORBIDDEN");
    }

    // ===== 삭제 =====

    @Test
    void 삭제하면_목록과_후기수에서_빠지고_다시_삭제하면_404() {
        ReviewCreateResponse created = reviewService.createReview(member.getId(), simpleCreateRequest());
        assertThat(reloadCourse().getReviewCount()).isEqualTo(1);

        reviewService.deleteReview(member.getId(), created.reviewId());

        assertThat(reloadCourse().getReviewCount()).isZero();
        assertThat(reviewService.getReviews(null, course.getId(), null, 10).reviews()).isEmpty();
        assertThatThrownBy(() -> reviewService.deleteReview(member.getId(), created.reviewId()))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("REVIEW_NOT_FOUND");
    }

    @Test
    void 남의_후기를_삭제하면_403() {
        Review review = saveReview(otherMember, "남의 후기");

        assertThatThrownBy(() -> reviewService.deleteReview(member.getId(), review.getId()))
                .isInstanceOf(ForbiddenException.class);
    }

    // ===== 테스트 데이터 =====

    private ReviewCreateRequest simpleCreateRequest() {
        return new ReviewCreateRequest(course.getId(), "좋아요", null, null, null, null, null);
    }

    private ReviewCreateRequest createRequestWithImage(String imageKey) {
        return new ReviewCreateRequest(course.getId(), "좋아요", null, null, null, null, imageKey);
    }

    private Member saveMember(String loginId) {
        return memberRepository.save(Member.builder()
                .loginId(loginId)
                .password("test")
                .email(loginId + "@test.com")
                .phone("01000000000")
                .build());
    }

    private void saveCompletion(Member runner, CompletionStatus status) {
        runningRecordRepository.save(RunningRecord.builder()
                .member(runner)
                .course(course)
                .elapsedSeconds(600)
                .completionStatus(status)
                .build());
    }

    private Review saveReview(Member writer, String content) {
        return saveReview(writer, content, null);
    }

    private Review saveReview(Member writer, String content, String imageUrl) {
        return reviewRepository.save(Review.builder()
                .course(course)
                .member(writer)
                .content(content)
                .imageUrl(imageUrl)
                .build());
    }

    private Long saveTag(String name, TagCategory category) {
        return tagRepository.save(Tag.builder().name(name).category(category).build()).getId();
    }

    // 후기 수는 DB에서 바로 더하고 빼므로(UPDATE 쿼리), 영속성 컨텍스트를 비우고 다시 읽는다
    private Course reloadCourse() {
        entityManager.flush();
        entityManager.clear();
        return courseRepository.findById(course.getId()).orElseThrow();
    }
}
