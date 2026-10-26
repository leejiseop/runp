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
     * 3. DB에서 조건에 맞는 코스를 정렬 기준대로 한 페이지만 가져옴
     * 4. 코스 하나씩 카드(CourseSummaryResponse)로 바꾸고, 페이지 정보와 함께 돌려줌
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

        Page<CourseSummaryResponse> courses = courseRepository.searchCourses(trimmedKeyword, code, pageable)
                .map(CourseSummaryResponse::from);  // Course -> 코스 카드

        return CourseListResponse.from(courses);
    }
}