package com.runb.api.modules.course.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.modules.course.dto.CourseDetailResponse;
import com.runb.api.modules.course.dto.CourseDetailResponse.TagSummary;
import com.runb.api.modules.course.dto.CourseListResponse;
import com.runb.api.modules.course.dto.CourseSort;
import com.runb.api.modules.course.dto.CourseSummaryResponse;
import com.runb.api.modules.course.repository.CourseDetailRow;
import com.runb.api.modules.course.repository.CourseLikeRepository;
import com.runb.api.modules.course.repository.CourseRepository;
import com.runb.api.modules.course.repository.CourseTagCount;
import com.runb.api.modules.course.repository.CourseTagRepository;
import com.runb.api.modules.running.entity.CompletionStatus;
import com.runb.api.modules.running.repository.RunningRecordRepository;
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
    private final RunningRecordRepository runningRecordRepository;   // 완주 여부 확인 (canLiked)

    /**
     * 코스 목록 조회
     * 1. 파라미터 검사 (검색어 길이, page, size)
     * 2. 검색어·자치구 코드가 없으면 ''로 바꿔서 조건을 건너뛰게 함
     * 3. DB에서 조건에 맞는 코스를 정렬 기준대로 한 페이지만, 카드(CourseSummaryResponse) 모양으로 가져옴
     * 4. 카드 목록과 페이지 정보를 함께 돌려줌
     *
     * @param keyword      코스명 검색어 (선택)
     * @param locationCode 대표 자치구 코드 (선택, 예: 11650)
     * @param sort         정렬 기준 (기본 LATEST)
     * @param page         페이지 번호 (0부터)
     * @param size         한 페이지당 개수
     */
    public CourseListResponse getCourses(String keyword, String locationCode, CourseSort sort, int page, int size) {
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
        Page<CourseSummaryResponse> courses = courseRepository.searchCourses(trimmedKeyword, code, pageable);

        return CourseListResponse.from(courses);
    }

    /**
     * 코스 상세 조회 (컨트롤러에서 코스 번호와 회원 번호를 받아서 상세 정보를 만들어 돌려줌)
     * 1. 삭제되지 않은 코스를 상세 화면에 필요한 칸만 골라 가져옴 (없으면 404)
     * 2. 이 코스의 태그를 카테고리(지형|노면|화장실|기타)마다 가장 많이 선택된 것 하나씩 고름
     * 3. 로그인했으면 좋아요 여부(liked)와 좋아요 가능 여부(canLiked = 완주했는지)를 확인, 비로그인이면 둘 다 false
     * 4. 1~3을 모아서 웹에 보낼 모양(CourseDetailResponse)으로 만들어 돌려줌
     *
     * @param courseId 코스 ID(주소 /api/courses/{courseId} 에서 꺼낸 값, 예: 5)
     * @param memberId 로그인한 회원 ID (로그인 토큰에서 꺼낸 값, 비로그인이면 null)
     */
    public CourseDetailResponse getCourse(Long courseId, Long memberId) {
        // 1. 코스 정보 꺼내기
        // findDetailById는 "있을 수도 없을 수도 있는 상자(Optional)"를 돌려줌, 없으면 404에러
        CourseDetailRow row = courseRepository.findDetailById(courseId)
                .orElseThrow(() -> new NotFoundException("COURSE_NOT_FOUND"));

        // 2. 대표 태그 고르기
        // countTagsByCourseId: 태그마다 몇 번 선택됐는지 많은 순서로 가져옴
        // pickTopTagPerCategory: 그중 카테고리마다 1등만 남김
        List<TagSummary> tags = pickTopTagPerCategory(courseTagRepository.countTagsByCourseId(courseId));

        //3. 좋아요 상태 확인
        // memberId가 null(비로그인)이면 && 뒤는 실행하지 않고 바로 false
        boolean liked = memberId != null
                && courseLikeRepository.existsByCourse_IdAndMember_IdAndDeletedAtIsNull(courseId, memberId); // 내가 좋아요를 눌렀나?
        boolean canLiked = memberId != null
                && runningRecordRepository.existsByMemberIdAndCourseIdAndCompletionStatusAndDeletedAtIsNull(
                memberId, courseId, CompletionStatus.COMPLETED); // 내가 이 코스를 완주했나? (완주 인정 기록이 있나)

        // 4. 모은 값으로 응답 만들기
        //    DB의 경로·지점은 지도 계산용 도형이라 웹(카카오맵)이 못 읽음 -> 위도·경도 숫자로 바꿔서 보냄
        return CourseDetailResponse.of(row, tags, liked, canLiked);
    }

    /**
     * 대표 태그 고르기
     * 받은 태그 목록은 이미 "많이 선택된 순서"로 줄 서 있음 (예: 언덕 2번, 평지 1번, 우레탄 1번)
     * -> 카테고리마다 맨 앞에 있는 태그 = 가장 많이 선택된 태그이므로, 그것 하나씩만 남김 (예: 지형=언덕, 노면=우레탄)
     * 선택된 태그가 없는 카테고리는 결과에서 빠짐
     */
    private List<TagSummary> pickTopTagPerCategory(List<CourseTagCount> tagCounts) {
        // 카테고리별 칸이 있는 상자 (꺼낼 때 지형, 노면, 화장실, 기타 순서로 나옴)
        Map<TagCategory, CourseTagCount> topTags = new EnumMap<>(TagCategory.class); // EnumMap: enum에 적힌 순서대로 꺼내짐
        for (CourseTagCount tagCount : tagCounts) {
            // DB에서 온 카테고리는 글자("TERRAIN"), 자바 카테고리 값(TagCategory.TERRAIN)으로 바꿈
            TagCategory category = TagCategory.valueOf(tagCount.getCategory());
            topTags.putIfAbsent(category, tagCount); // 칸이 비어 있을 때만 넣고, 이미 있으면 넘어감 -> 각 칸에 처음 들어간 태그(1등)만 남음
        }

        // 상자에 남은 1등 태그들을 웹에 보낼 모양(TagSummary)으로 바꿔서 목록으로 돌려줌
        return topTags.entrySet().stream()
                .map(entry -> new TagSummary(
                        entry.getKey(), // 카테고리 (예: TERRAIN)
                        entry.getKey().getDisplayName(), // 카테고리 이름 (예:"지형")
                        entry.getValue().getTagId(), // 태그 번호
                        entry.getValue().getName()))// 태그 이름(예: "언덕")
                .toList();
    }
}
