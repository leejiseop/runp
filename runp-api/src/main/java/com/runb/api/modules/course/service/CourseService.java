package com.runb.api.modules.course.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.modules.course.dto.CourseDetailResponse;
import com.runb.api.modules.course.dto.CourseListResponse;
import com.runb.api.modules.course.dto.CourseSort;
import com.runb.api.modules.course.dto.CourseSummaryResponse;
import com.runb.api.modules.course.entity.Course;
import com.runb.api.modules.course.repository.CourseLikeRepository;
import com.runb.api.modules.course.repository.CourseRepository;
import com.runb.api.modules.course.repository.CourseTagCount;
import com.runb.api.modules.course.repository.CourseTagRepository;
import com.runb.api.modules.location.repository.LocationRepository;
import com.runb.api.modules.tag.dto.TagItemResponse;
import com.runb.api.modules.tag.entity.TagCategory;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 코스 조회 기능 (목록, 상세)
 * 코스 등록(GpsCourseService)과 파일이 겹치지 않게 따로 둠
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true) // 조회만 하므로 읽기 전용
public class CourseService {

    // 검색어 최대 길이 (노션: 최대 30자, 코스명 길이와 같음)
    private static final int MAX_KEYWORD_LENGTH = 30;

    // 한 페이지 최대 개수 (너무 큰 size로 한 번에 많이 가져가는 것을 막음)
    private static final int MAX_PAGE_SIZE = 50;

    private final CourseRepository courseRepository;
    private final CourseTagRepository courseTagRepository;
    private final CourseLikeRepository courseLikeRepository;
    private final LocationRepository locationRepository;   // 자치구 이름 (코스 상세)

    /**
     * 코스 목록 조회
     * 1. 파라미터 검사 (검색어 길이, page, size)
     * 2. 검색어·자치구 코드가 없으면 ''로 바꿔서 조건을 건너뛰게 함
     * 3. DB에서 조건에 맞는 코스를 정렬 기준대로 한 페이지만, 카드(CourseSummaryResponse) 모양으로 가져옴
     *      (카드마다 내가 좋아요를 눌렀는지(liked)도 같이 계산, 비로그인이면 false)
     * 4. 카드 목록과 페이지 정보를 함께 돌려줌
     *
     * @param keyword      코스명 검색어 (선택)
     * @param locationCode 대표 자치구 코드 (선택, 예: 11650)
     * @param sort         정렬 기준 (기본 LATEST)
     * @param page         페이지 번호 (0부터)
     * @param size         한 페이지당 개수
     * @param memberId     로그인한 회원 ID (카드마다 liked 계산용, 비로그인이면 null)
     */
    public CourseListResponse getCourses(String keyword, String locationCode, CourseSort sort, int page, int size, Long memberId) {
        String trimmedKeyword = keyword == null ? "" : keyword.strip();
        if (trimmedKeyword.length() > MAX_KEYWORD_LENGTH) {
            throw new BadRequestException("KEYWORD_TOO_LONG");
        }
        if (page < 0) {
            throw new BadRequestException("INVALID_PAGE");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BadRequestException("INVALID_PAGE_SIZE");
        }

        String code = locationCode == null ? "" : locationCode.strip();
        Pageable pageable = PageRequest.of(page, size, sort.toSort());

        // Repository가 카드에 필요한 칸만 골라서 바로 CourseSummaryResponse로 만들어 줌
        Page<CourseSummaryResponse> courses = courseRepository.searchCourses(trimmedKeyword, code, memberId, pageable);

        return CourseListResponse.from(courses);
    }

    /**
     * 코스 상세 조회 (컨트롤러에서 코스 번호와 회원 번호를 받아서 상세 정보를 만들어 돌려줌)
     * 1. 삭제되지 않은 코스를 꺼내고 (없으면 404), 대표 자치구 이름은 따로 꺼냄
     * 2. 이 코스의 태그를 카테고리(지형|노면|화장실|기타)마다 가장 많이 선택된 것 하나씩 고름
     * 3. 로그인했으면 내가 좋아요를 눌렀는지(liked)를 확인, 비로그인이면 false
     *    (좋아요는 로그인한 회원이면 누구나 누를 수 있음 - 완주하지 않아도 됨)
     * 4. 1~3을 모아서 웹에 보낼 모양(CourseDetailResponse)으로 만들어 돌려줌
     *
     * @param courseId 코스 ID(주소 /api/courses/{courseId} 에서 꺼낸 값, 예: 5)
     * @param memberId 로그인한 회원 ID (로그인 토큰에서 꺼낸 값, 비로그인이면 null)
     */
    public CourseDetailResponse getCourse(Long courseId, Long memberId) {
        // 1. 코스 꺼내기 (없거나 삭제됐으면 404)
        Course course = courseRepository.findByIdAndDeletedAtIsNull(courseId)
                .orElseThrow(() -> new NotFoundException("COURSE_NOT_FOUND"));
        // 자치구 이름은 따로 꺼냄 (자치구 엔티티를 통째로 읽으면 경계 도형까지 읽어서 무거움)
        // course.getLocation().getId(): 코스를 꺼낼 때 이미 알고 있는 자치구 번호만 꺼냄 (자치구 테이블은 안 읽음)
        String locationName = locationRepository.findNameById(course.getLocation().getId());

        // 2. 대표 태그 고르기
        // countTagsByCourseId: 태그마다 몇 번 선택됐는지 많은 순서로 가져옴
        // pickTopTagPerCategory: 그중 카테고리마다 1등만 남김
        List<TagItemResponse> tags = pickTopTagPerCategory(courseTagRepository.countTagsByCourseId(courseId));

        // 3. 좋아요 상태 확인
        // memberId가 null(비로그인)이면 && 뒤는 실행하지 않고 바로 false
        boolean liked = memberId != null
                && courseLikeRepository.existsByCourse_IdAndMember_IdAndDeletedAtIsNull(courseId, memberId); // 내가 좋아요를 눌렀나?

        // 4. 모은 값으로 응답 만들기
        //    DB의 경로·지점은 지도 계산용 도형이라 웹(카카오맵)이 못 읽음 -> 위도·경도 숫자로 바꿔서 보냄
        return CourseDetailResponse.of(course, locationName, tags, liked);
    }

    /**
     * 대표 태그 고르기
     * 받은 태그 목록은 이미 "많이 선택된 순서"로 줄 서 있음 (예: 언덕 2번, 평지 1번, 우레탄 1번)
     * -> 카테고리마다 맨 앞에 있는 태그 = 가장 많이 선택된 태그이므로, 그것 하나씩만 남김 (예: 지형=언덕, 노면=우레탄)
     * 선택된 태그가 없는 카테고리는 결과에서 빠짐
     */
    private List<TagItemResponse> pickTopTagPerCategory(List<CourseTagCount> tagCounts) {
        // 카테고리별 칸이 있는 상자 (꺼낼 때 지형, 노면, 화장실, 기타 순서로 나옴)
        Map<TagCategory, CourseTagCount> topTags = new EnumMap<>(TagCategory.class); // EnumMap: enum에 적힌 순서대로 꺼내짐
        for (CourseTagCount tagCount : tagCounts) {
            // DB에서 온 카테고리는 글자("TERRAIN"), TagCategory enum 값(TagCategory.TERRAIN)으로 바꿈
            TagCategory category = TagCategory.valueOf(tagCount.getCategory());
            topTags.putIfAbsent(category, tagCount); // 칸이 비어 있을 때만 넣고, 이미 있으면 넘어감 -> 각 칸에 처음 들어간 태그(1등)만 남음
        }

        // 상자에 남은 1등 태그들을 웹에 보낼 모양(TagItemResponse)으로 바꿔서 목록으로 돌려줌
        return topTags.entrySet().stream()
                .map(entry -> new TagItemResponse(
                        entry.getValue().getTagId(), // 태그 번호
                        entry.getKey(),              // 카테고리 (예: TERRAIN)
                        entry.getValue().getName())) // 태그 이름 (예: "언덕")
                .toList();
    }

    /**
     * 내가 만든 코스 목록 (마이페이지 > 내 러닝 기록 > 만든 코스)
     * 최신 등록순으로 한 페이지만, 코스 목록과 같은 카드 모양으로 돌려줌
     * page·size 검사 기준은 코스 목록과 같음
     *
     * @param memberId 로그인한 회원 (토큰에서 꺼낸 값)
     */
    public CourseListResponse getMyCourses(Long memberId, int page, int size) {
        if (page < 0) {
            throw new BadRequestException("INVALID_PAGE");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BadRequestException("INVALID_PAGE_SIZE");
        }

        Pageable pageable = PageRequest.of(page, size, CourseSort.LATEST.toSort());
        return CourseListResponse.from(courseRepository.findMyCourses(memberId, pageable));
    }
}