package com.runb.api.modules.course.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.modules.course.dto.CourseListResponse;
import com.runb.api.modules.course.dto.CourseSort;
import com.runb.api.modules.course.dto.CourseSummaryResponse;
import com.runb.api.modules.course.repository.CourseRepository;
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