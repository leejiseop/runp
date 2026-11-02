package com.runb.api.modules.course.controller;

import com.runb.api.config.SecurityConfig;
import com.runb.api.global.dto.CoordinateResponse;
import com.runb.api.global.security.JwtProvider;
import com.runb.api.modules.course.dto.CourseCreateRequest;
import com.runb.api.modules.course.dto.CourseCreateResponse;
import com.runb.api.modules.course.dto.CourseRecordCreateRequest;
import com.runb.api.modules.course.dto.CourseRecordCreateResponse;
import com.runb.api.modules.course.dto.CourseSimilarRequest;
import com.runb.api.modules.course.dto.CourseSimilarResponse;
import com.runb.api.modules.course.entity.CourseType;
import com.runb.api.modules.course.entity.SourceType;
import com.runb.api.modules.course.service.GpsCourseService;
import com.runb.api.modules.running.entity.CompletionStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * GPS 코스 API 컨트롤러 테스트 (트랙 등록 / 유사 코스 조회 / 기존 코스 완주 기록)
 * 서비스는 가짜(MockitoBean)로 바꾸고, 컨트롤러가 맡은 것만 확인
 * - 로그인 확인(토큰 없으면 401), 요청 검사(@Valid -> 400), 성공 상태 코드(201/200)
 * 판정/저장 로직은 GpsCourseServiceTest에서 확인 (DrawCourseControllerTest와 같은 방식)
 */
@WebMvcTest(GpsCourseController.class)
@Import(SecurityConfig.class) // 실제 보안 규칙(토큰 필요 여부)을 그대로 적용
class GpsCourseControllerTest {
    private static final String ACCESS_TOKEN = "access";
    private static final Long MEMBER_ID = 7L;

    @Autowired
    private MockMvc mockMvc; // 서버를 띄우지 않고 가짜 HTTP 요청을 보내는 도구

    @MockitoBean
    private GpsCourseService gpsCourseService; // 가짜 서비스: 정해 준 값만 돌려줌

    // SecurityConfig 의 JWT 필터가 쓰는 빈. ACCESS_TOKEN 을 MEMBER_ID 로 풀어주도록 정해 둔다
    @MockitoBean
    private JwtProvider jwtProvider;

    @BeforeEach
    void setUp() {
        when(jwtProvider.parseAccessToken(ACCESS_TOKEN)).thenReturn(MEMBER_ID);
    }

    // ===== 트랙 등록 (POST /api/gps/courses) =====

    @Test
    void 트랙_등록에_성공하면_201로_코스와_첫_기록_ID를_돌려준다() throws Exception {
        when(gpsCourseService.createGpsCourse(eq(MEMBER_ID), any(CourseCreateRequest.class)))
                .thenReturn(new CourseCreateResponse(
                        3L, MEMBER_ID, "GPS 코스", SourceType.GPS, CourseType.ONE_WAY, 1520, "강서구",
                        new CoordinateResponse(37.52, 126.93), new CoordinateResponse(37.53, 126.92),
                        null, "https://cdn.test/course/thumb/a.png", 1, 0, 0, 11L));

        mockMvc.perform(authorized("/api/gps/courses", courseBody(1520)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(201))
                .andExpect(jsonPath("$.data.courseId").value(3))
                .andExpect(jsonPath("$.data.sourceType").value("GPS"))
                .andExpect(jsonPath("$.data.completionCount").value(1))   // 만든 사람 = 첫 완주자
                .andExpect(jsonPath("$.data.recordId").value(11));        // 함께 저장된 첫 기록
    }

    @Test
    void 트랙_등록은_토큰이_없으면_401이고_서비스를_부르지_않는다() throws Exception {
        mockMvc.perform(post("/api/gps/courses").contentType(MediaType.APPLICATION_JSON).content(courseBody(1520)))
                .andExpect(status().isUnauthorized());
        verify(gpsCourseService, never()).createGpsCourse(any(), any());
    }

    @Test
    void 트랙_등록은_거리가_1km_미만이면_400이고_서비스를_부르지_않는다() throws Exception {
        // 프론트 constants/gpsCourse.js 의 'Bad Request - COURSE_DISTANCE_TOO_SHORT' 키와 같은 형식인지도 함께 확인
        mockMvc.perform(authorized("/api/gps/courses", courseBody(999)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bad Request - COURSE_DISTANCE_TOO_SHORT"));
        verify(gpsCourseService, never()).createGpsCourse(any(), any());
    }

    // ===== 유사 코스 조회 (POST /api/gps/courses/similar) =====

    @Test
    void 비슷한_코스가_없으면_200이고_similarCourse가_비어_있다() throws Exception {
        when(gpsCourseService.findSimilarCourse(any(CourseSimilarRequest.class)))
                .thenReturn(CourseSimilarResponse.empty());

        // 같은 코스가 없어도 에러가 아니라 200 (프론트는 바로 새 코스 등록으로)
        mockMvc.perform(authorized("/api/gps/courses/similar", pathOnlyBody()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.similarCourse").isEmpty());
    }

    @Test
    void 유사_코스_조회는_토큰이_없으면_401이고_서비스를_부르지_않는다() throws Exception {
        mockMvc.perform(post("/api/gps/courses/similar").contentType(MediaType.APPLICATION_JSON).content(pathOnlyBody()))
                .andExpect(status().isUnauthorized());
        verify(gpsCourseService, never()).findSimilarCourse(any());
    }

    // ===== 기존 코스 완주 기록 (POST /api/gps/courses/{courseId}/records) =====

    @Test
    void 완주_기록에_성공하면_201로_기록과_최신_완주_수를_돌려준다() throws Exception {
        when(gpsCourseService.createCourseRecord(eq(MEMBER_ID), eq(3L), any(CourseRecordCreateRequest.class)))
                .thenReturn(new CourseRecordCreateResponse(
                        21L, 3L, 1478, 1500, 1015, CompletionStatus.COMPLETED, 2));

        mockMvc.perform(authorized("/api/gps/courses/3/records", recordBody()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.recordId").value(21))
                .andExpect(jsonPath("$.data.completionStatus").value("COMPLETED"))
                .andExpect(jsonPath("$.data.completionCount").value(2));
    }

    @Test
    void 완주_기록은_토큰이_없으면_401이고_서비스를_부르지_않는다() throws Exception {
        mockMvc.perform(post("/api/gps/courses/3/records").contentType(MediaType.APPLICATION_JSON).content(recordBody()))
                .andExpect(status().isUnauthorized());
        verify(gpsCourseService, never()).createCourseRecord(any(), any(), any());
    }

    // ===== 테스트를 짧게 쓰기 위한 도우미 =====

    /** 로그인한 회원의 POST 요청 (Authorization: Bearer 토큰) */
    private MockHttpServletRequestBuilder authorized(String url, String body) {
        return post(url)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS_TOKEN)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    /** 트랙 등록 요청 본문 (필수 칸만, 거리만 바꿔 가며 사용) */
    private String courseBody(int distanceM) {
        return """
                {
                  "courseName": "GPS 코스",
                  "courseType": "ONE_WAY",
                  "distanceM": %d,
                  "path": [
                    { "latitude": 37.52, "longitude": 126.93 },
                    { "latitude": 37.53, "longitude": 126.92 }
                  ],
                  "thumbnailKey": "course/thumb/a.png",
                  "startedAt": "2026-10-23T06:30:00+09:00",
                  "endedAt": "2026-10-23T07:05:00+09:00",
                  "elapsedSec": 1500
                }
                """.formatted(distanceM);
    }

    /** 유사 코스 조회 요청 본문 (경로만) */
    private String pathOnlyBody() {
        return """
                {
                  "path": [
                    { "latitude": 37.52, "longitude": 126.93 },
                    { "latitude": 37.53, "longitude": 126.92 }
                  ]
                }
                """;
    }

    /** 완주 기록 요청 본문 */
    private String recordBody() {
        return """
                {
                  "path": [
                    { "latitude": 37.52, "longitude": 126.93 },
                    { "latitude": 37.53, "longitude": 126.92 }
                  ],
                  "startedAt": "2026-10-23T06:30:00+09:00",
                  "endedAt": "2026-10-23T07:05:00+09:00",
                  "elapsedSec": 1500
                }
                """;
    }
}