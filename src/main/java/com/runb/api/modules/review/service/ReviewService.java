package com.runb.api.modules.review.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.ConflictException;
import com.runb.api.exception.ForbiddenException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.modules.course.entity.Course;
import com.runb.api.modules.course.repository.CourseNameView;
import com.runb.api.modules.course.repository.CourseRepository;
import com.runb.api.modules.image.service.ImageDeleteService;
import com.runb.api.modules.image.service.ImageKeyValidator;
import com.runb.api.modules.image.service.ImageUrlResolver;
import com.runb.api.modules.image.type.ImagePurpose;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import com.runb.api.modules.review.dto.MyReviewListResponse;
import com.runb.api.modules.review.dto.MyReviewResponse;
import com.runb.api.modules.review.dto.ReviewCreateRequest;
import com.runb.api.modules.review.dto.ReviewCreateResponse;
import com.runb.api.modules.review.dto.ReviewListResponse;
import com.runb.api.modules.review.dto.ReviewListResponse.ReviewItem;
import com.runb.api.modules.tag.dto.TagItemResponse;
import com.runb.api.modules.review.dto.ReviewUpdateRequest;
import com.runb.api.modules.review.dto.ReviewUpdateResponse;
import com.runb.api.modules.review.entity.Review;
import com.runb.api.modules.review.repository.ReviewRepository;
import com.runb.api.modules.running.entity.CompletionStatus;
import com.runb.api.modules.running.entity.RunningRecord;
import com.runb.api.modules.running.repository.RunningRecordRepository;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 후기 목록 조회 / 작성 / 수정 / 삭제
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReviewService {

    // 목록 한 번에 조회할 최대 개수
    private static final int MAX_PAGE_SIZE = 20;

    private final ReviewRepository reviewRepository;
    private final ReviewTagService reviewTagService;
    private final CourseRepository courseRepository;
    private final MemberRepository memberRepository;
    private final RunningRecordRepository runningRecordRepository;
    private final ImageKeyValidator imageKeyValidator;
    private final ImageDeleteService imageDeleteService;
    private final ImageUrlResolver imageUrlResolver;

    /**
     * 후기 목록 (최신순, cursor 방식)
     * hasNext 를 알기 위해 size + 1 개를 조회하고, 넘치면 마지막 하나를 버린다
     *
     * @param memberId 로그인한 회원. 비로그인이면 null (mine 이 항상 false)
     * @param cursor   이전 응답의 nextCursor. null 이면 첫 페이지
     */
    public ReviewListResponse getReviews(Long memberId, Long courseId, Long cursor, int size) {
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BadRequestException("INVALID_PAGE_SIZE");
        }
        // 코스 엔티티는 쓰지 않으므로 존재 여부만 확인한다
        if (!courseRepository.existsByIdAndDeletedAtIsNull(courseId)) {
            throw new NotFoundException("COURSE_NOT_FOUND");
        }

        Limit limit = Limit.of(size + 1);
        List<Review> reviews = cursor == null
                ? reviewRepository.findByCourseIdAndDeletedAtIsNullOrderByIdDesc(courseId, limit)
                : reviewRepository.findByCourseIdAndIdLessThanAndDeletedAtIsNullOrderByIdDesc(courseId, cursor, limit);

        boolean hasNext = reviews.size() > size;
        List<Review> page = hasNext ? reviews.subList(0, size) : reviews;
        Long nextCursor = hasNext ? page.getLast().getId() : null;

        Map<Long, List<TagItemResponse>> tagsByReviewId =
                reviewTagService.findTagsByReviewId(page.stream().map(Review::getId).toList());

        List<ReviewItem> items = page.stream()
                .map(review -> new ReviewItem(
                        review.getId(),
                        review.getContent(),
                        review.getImageUrl(),
                        review.getCreatedAt(),
                        // getMember().getId() 는 지연 로딩 프록시에서도 회원을 조회하지 않고 ID만 꺼낸다
                        review.getMember().getId().equals(memberId),
                        tagsByReviewId.getOrDefault(review.getId(), List.of())
                ))
                .toList();
        return new ReviewListResponse(items, hasNext, nextCursor);
    }

    /**
     * 내가 쓴 후기 (마이페이지 > 내 러닝 기록 > 쓴 후기). 최신순, cursor 방식 (후기 목록과 같음)
     * hasNext 를 알기 위해 size + 1 개를 조회하고, 넘치면 마지막 하나를 버린다
     * 태그는 이 페이지의 후기들 것만 한 번에 조회해서 붙인다 (후기마다 따로 조회하지 않음)
     *
     * @param memberId 로그인한 회원 (토큰에서 꺼낸 값)
     * @param cursor   이전 응답의 nextCursor. null 이면 첫 페이지
     */
    public MyReviewListResponse getMyReviews(Long memberId, Long cursor, int size) {
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BadRequestException("INVALID_PAGE_SIZE");
        }

        Limit limit = Limit.of(size + 1);
        List<Review> reviews = cursor == null
                ? reviewRepository.findByMemberIdAndDeletedAtIsNullOrderByIdDesc(memberId, limit)
                : reviewRepository.findByMemberIdAndIdLessThanAndDeletedAtIsNullOrderByIdDesc(memberId, cursor, limit);

        boolean hasNext = reviews.size() > size;
        List<Review> page = hasNext ? reviews.subList(0, size) : reviews;
        Long nextCursor = hasNext ? page.getLast().getId() : null;

        Map<Long, String> courseNameById = findCourseNames(page);
        Map<Long, List<TagItemResponse>> tagsByReviewId =
                reviewTagService.findTagsByReviewId(page.stream().map(Review::getId).toList());

        List<MyReviewResponse> items = page.stream()
                .map(review -> {
                    // getCourse().getId() 는 지연 로딩 프록시에서도 코스를 조회하지 않고 ID만 꺼낸다
                    Long courseId = review.getCourse().getId();
                    return new MyReviewResponse(
                            review.getId(),
                            courseId,
                            courseNameById.get(courseId),
                            review.getContent(),
                            review.getImageUrl(),
                            review.getCreatedAt(),
                            tagsByReviewId.getOrDefault(review.getId(), List.of())
                    );
                })
                .toList();

        long totalCount = reviewRepository.countByMemberIdAndDeletedAtIsNull(memberId);
        return new MyReviewListResponse(items, hasNext, nextCursor, totalCount);
    }

    /**
     * 후기들이 달린 코스의 이름을 한 번에 조회해서 코스 ID → 이름으로 돌려준다
     * 후기마다 코스를 조회하면 N+1 이 되므로 코스 ID 를 모아 IN 으로 한 번만 조회하고,
     * 코스 엔티티 대신 ID·이름만 가져온다 (엔티티는 경로 path 까지 읽어서 무겁다)
     */
    private Map<Long, String> findCourseNames(List<Review> reviews) {
        Set<Long> courseIds = reviews.stream()
                .map(review -> review.getCourse().getId())
                .collect(Collectors.toSet());
        if (courseIds.isEmpty()) {
            return Map.of();
        }
        return courseRepository.findNamesByIdIn(courseIds).stream()
                .collect(Collectors.toMap(CourseNameView::getId, CourseNameView::getName));
    }

    /**
     * 후기 작성. 중간에 하나라도 실패하면 @Transactional에 의해 저장한 것까지 전부 취소
     *
     * 작성 조건 (명세): 이 코스의 완주 기록이 있어야 하고(없으면 403),
     * 삭제하지 않은 내 후기 수 < 내 완주 기록 수 여야 한다(아니면 409)
     *
     * @param memberId 후기를 쓰는 회원 (로그인한 회원, 컨트롤러에서 @AuthenticationPrincipal 로 받는다)
     */
    @Transactional
    public ReviewCreateResponse createReview(Long memberId, ReviewCreateRequest request) {

        // 1. 코스와 회원
        Course course = findCourse(request.courseId());
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new NotFoundException("MEMBER_NOT_FOUND"));

        // 2. 작성 가능 횟수 확인
        //    DB unique 제약으로는 횟수를 막을 수 없어서, 내 완주 기록을 FOR UPDATE 로 잠근 뒤 개수를 비교한다
        //    (같은 회원의 동시 요청은 여기서 한 줄로 세워진다)
        List<RunningRecord> completions = runningRecordRepository
                .findAllByMemberIdAndCourseIdAndCompletionStatusAndDeletedAtIsNull(
                        memberId, course.getId(), CompletionStatus.COMPLETED);
        if (completions.isEmpty()) {
            throw new ForbiddenException("COURSE_NOT_COMPLETED");
        }
        long myReviewCount = reviewRepository.countByMemberIdAndCourseIdAndDeletedAtIsNull(memberId, course.getId());
        if (myReviewCount >= completions.size()) {
            throw new ConflictException("REVIEW_LIMIT_EXCEEDED");
        }

        // 3. 사진 키 검증 (보냈을 때만)
        String imageUrl = imageUrlResolver.toUrl(request.imageKey());
        if (imageUrl != null) {
            validateImageKey(request.imageKey(), imageUrl);
        }

        // 4. 후기 저장
        Review review = Review.builder()
                .course(course)
                .member(member)
                .content(request.content())
                .imageUrl(imageUrl) // 키 -> 화면에서 쓸 주소
                .build();
        reviewRepository.save(review);

        // 5. 태그 연결 (후기가 저장돼서 ID가 생긴 뒤에 진행)
        reviewTagService.saveTags(review, request);

        // 6. 코스의 후기 수 +1
        courseRepository.increaseReviewCount(course.getId());

        return ReviewCreateResponse.from(review);
    }

    /**
     * 후기 수정 (내용, 사진). 보낸 항목만 바꾼다
     * 사진을 교체·삭제하면 기존 사진은 커밋 후 S3에서도 지운다
     */
    @Transactional
    public ReviewUpdateResponse updateReview(Long memberId, Long reviewId, ReviewUpdateRequest request) {
        Review review = findMyReview(memberId, reviewId);

        // imageKey(교체)와 deleteImage(삭제)를 같이 보내면 의도가 모호하다
        if (request.imageKey() != null && request.shouldDeleteImage()) {
            throw new BadRequestException("IMAGE_KEY_WITH_DELETE_IMAGE");
        }

        String oldImageUrl = review.getImageUrl();
        String newImageUrl = imageUrlResolver.toUrl(request.imageKey());
        boolean contentChanged = request.content() != null && !request.content().equals(review.getContent());
        boolean imageReplaced = newImageUrl != null && !newImageUrl.equals(oldImageUrl);
        boolean imageDeleted = request.shouldDeleteImage() && oldImageUrl != null;
        if (!contentChanged && !imageReplaced && !imageDeleted) {
            throw new BadRequestException("NO_CHANGES");
        }

        if (contentChanged) {
            review.updateContent(request.content());
        }
        if (imageReplaced) {
            validateImageKey(request.imageKey(), newImageUrl);
            review.changeImage(newImageUrl);
        }
        if (imageDeleted) {
            review.changeImage(null);
        }
        if (imageReplaced || imageDeleted) {
            imageDeleteService.deleteAfterCommitByUrl(oldImageUrl);
        }

        // updatedAt 은 DB에 반영(flush)될 때 채워지므로, 응답에 담기 전에 먼저 반영한다
        reviewRepository.flush();

        return ReviewUpdateResponse.from(review);
    }

    /**
     * 후기 삭제 (soft delete). 삭제 시각을 기록하고 이후 조회·작성 가능 횟수 계산에서 뺀다
     * 코스의 후기 수에서도 뺀다 (명세: 삭제된 후기는 후기 수·태그 집계에서 제외)
     */
    @Transactional
    public void deleteReview(Long memberId, Long reviewId) {
        Review review = findMyReview(memberId, reviewId);
        review.delete();
        courseRepository.decreaseReviewCount(review.getCourse().getId());
    }

    /**
     * 삭제되지 않은 코스. 없으면 404
     */
    private Course findCourse(Long courseId) {
        return courseRepository.findById(courseId)
                .filter(course -> course.getDeletedAt() == null)
                .orElseThrow(() -> new NotFoundException("COURSE_NOT_FOUND"));
    }

    /**
     * 수정·삭제 대상 후기. 없거나 삭제됐으면 404, 내가 쓴 후기가 아니면 403
     */
    private Review findMyReview(Long memberId, Long reviewId) {
        Review review = reviewRepository.findByIdAndDeletedAtIsNull(reviewId)
                .orElseThrow(() -> new NotFoundException("REVIEW_NOT_FOUND"));
        if (!Objects.equals(review.getMember().getId(), memberId)) {
            throw new ForbiddenException("REVIEW_FORBIDDEN");
        }
        return review;
    }

    /**
     * imageKey 는 클라이언트가 보낸 값이라 그대로 믿지 않는다
     * 1. review/ 디렉터리 키인지, S3에 실제로 올라갔는지, 크기·형식이 맞는지 (ImageKeyValidator)
     * 2. 다른 후기에서 이미 쓰는 사진이 아닌지 (저장되는 값이 CDN 주소라 주소로 비교)
     */
    private void validateImageKey(String imageKey, String imageUrl) {
        imageKeyValidator.validate(ImagePurpose.REVIEW, imageKey);
        if (reviewRepository.existsByImageUrl(imageUrl)) {
            throw new BadRequestException("IMAGE_KEY_ALREADY_USED");
        }
    }
}
