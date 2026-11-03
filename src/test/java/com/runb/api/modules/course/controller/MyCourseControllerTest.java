package com.runb.api.modules.course.controller;

import com.runb.api.config.SecurityConfig;
import com.runb.api.exception.BadRequestException;
import com.runb.api.global.security.JwtProvider;
import com.runb.api.modules.course.dto.CourseListResponse;
import com.runb.api.modules.course.dto.CourseSummaryResponse;
import com.runb.api.modules.course.service.CourseService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(MyCourseController.class)
@Import(SecurityConfig.class)
class MyCourseControllerTest {

    private static final String ACCESS_TOKEN = "access";
    private static final Long MEMBER_ID = 7L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CourseService courseService;

    // SecurityConfig 의 JWT 필터가 쓰는 빈. ACCESS_TOKEN 을 MEMBER_ID 로 풀어주도록 정해 둔다
    @MockitoBean
    private JwtProvider jwtProvider;

    @BeforeEach
    void setUp() {
        when(jwtProvider.parseAccessToken(ACCESS_TOKEN)).thenReturn(MEMBER_ID);
    }

    @Test
    void 토큰의_회원이_만든_코스를_200으로_돌려준다() throws Exception {
        CourseSummaryResponse course = new CourseSummaryResponse(
                3L, "망원 한강 코스", "마포구", 4500, 10, 20, 5,
                "https://cdn.test/thumb.png", OffsetDateTime.parse("2026-10-12T07:00:00+09:00"), false);
        when(courseService.getMyCourses(MEMBER_ID, 0, 20)).thenReturn(new CourseListResponse(List.of(course), 0, 20, 1, false));

        mockMvc.perform(get("/api/members/me/courses").header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.courses[0].courseId").value(3))
                .andExpect(jsonPath("$.data.courses[0].courseName").value("망원 한강 코스"))
                .andExpect(jsonPath("$.data.courses[0].locationName").value("마포구"))
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.hasNext").value(false));
    }

    @Test
    void page_와_size_를_서비스에_그대로_넘긴다() throws Exception {
        when(courseService.getMyCourses(MEMBER_ID, 2, 5)).thenReturn(new CourseListResponse(List.of(), 2, 5, 0, false));

        mockMvc.perform(get("/api/members/me/courses?page=2&size=5").header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isOk());
        verify(courseService).getMyCourses(MEMBER_ID, 2, 5);
    }

    @Test
    void 토큰_없이_조회하면_401() throws Exception {
        mockMvc.perform(get("/api/members/me/courses"))
                .andExpect(status().isUnauthorized());
        verify(courseService, never()).getMyCourses(any(), anyInt(), anyInt());
    }

    @Test
    void size_가_범위를_벗어나면_400() throws Exception {
        when(courseService.getMyCourses(MEMBER_ID, 0, 100)).thenThrow(new BadRequestException("INVALID_PAGE_SIZE"));

        mockMvc.perform(get("/api/members/me/courses?size=100").header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("INVALID_PAGE_SIZE"));
    }
}
