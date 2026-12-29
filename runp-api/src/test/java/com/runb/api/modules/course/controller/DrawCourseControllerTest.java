package com.runb.api.modules.course.controller;

import com.runb.api.config.SecurityConfig;
import com.runb.api.global.dto.CoordinateResponse;
import com.runb.api.global.security.JwtProvider;
import com.runb.api.modules.course.dto.DrawCourseCreateRequest;
import com.runb.api.modules.course.dto.DrawCourseCreateResponse;
import com.runb.api.modules.course.entity.CourseType;
import com.runb.api.modules.course.entity.SourceType;
import com.runb.api.modules.course.service.GpsCourseService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DrawCourseController.class)
@Import(SecurityConfig.class)
class DrawCourseControllerTest {

    private static final String ACCESS_TOKEN = "access";
    private static final Long MEMBER_ID = 7L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private GpsCourseService gpsCourseService;

    // SecurityConfig 의 JWT 필터가 쓰는 빈. ACCESS_TOKEN 을 MEMBER_ID 로 풀어주도록 정해 둔다
    @MockitoBean
    private JwtProvider jwtProvider;

    @BeforeEach
    void setUp() {
        when(jwtProvider.parseAccessToken(ACCESS_TOKEN)).thenReturn(MEMBER_ID);
    }

    @Test
    void 그리기_등록에_성공하면_201로_코스를_돌려준다() throws Exception {
        when(gpsCourseService.createDrawCourse(eq(MEMBER_ID), any(DrawCourseCreateRequest.class)))
                .thenReturn(new DrawCourseCreateResponse(
                        3L, MEMBER_ID, "그리기 코스", SourceType.DRAW, CourseType.ONE_WAY, 1520, "마포구",
                        new CoordinateResponse(37.52, 126.93), new CoordinateResponse(37.53, 126.92),
                        null, "https://cdn.test/course/thumb/a.png", 0, 0, 0));

        mockMvc.perform(authorized(body(1520)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(201))
                .andExpect(jsonPath("$.data.courseId").value(3))
                .andExpect(jsonPath("$.data.sourceType").value("DRAW"))
                .andExpect(jsonPath("$.data.completionCount").value(0))
                .andExpect(jsonPath("$.data.recordId").doesNotExist());
    }

    @Test
    void 토큰이_없으면_401이고_서비스를_부르지_않는다() throws Exception {
        mockMvc.perform(post("/api/courses/draw").contentType(MediaType.APPLICATION_JSON).content(body(1520)))
                .andExpect(status().isUnauthorized());
        verify(gpsCourseService, never()).createDrawCourse(any(), any());
    }

    @Test
    void 거리가_1km_미만이면_400이고_서비스를_부르지_않는다() throws Exception {
        mockMvc.perform(authorized(body(999)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bad Request - COURSE_DISTANCE_TOO_SHORT"));
        verify(gpsCourseService, never()).createDrawCourse(any(), any());
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder authorized(String body) {
        return post("/api/courses/draw")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS_TOKEN)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private String body(int distanceM) {
        return """
                {
                  "courseName": "그리기 코스",
                  "courseType": "ONE_WAY",
                  "distanceM": %d,
                  "path": [
                    { "latitude": 37.52, "longitude": 126.93 },
                    { "latitude": 37.53, "longitude": 126.92 }
                  ],
                  "thumbnailKey": "course/thumb/a.png"
                }
                """.formatted(distanceM);
    }
}
