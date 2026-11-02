package com.runb.api.modules.crew.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.runb.api.config.SecurityConfig;
import com.runb.api.exception.ForbiddenException;
import com.runb.api.global.security.JwtProvider;
import com.runb.api.modules.crew.dto.CrewListResponse;
import com.runb.api.modules.crew.dto.CrewSort;
import com.runb.api.modules.crew.dto.CrewSummaryResponse;
import com.runb.api.modules.crew.dto.CrewWaitingRoomResponse;
import com.runb.api.modules.crew.dto.RecruitmentStatus;
import com.runb.api.modules.crew.service.CrewService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@WebMvcTest(CrewController.class)
@Import({SecurityConfig.class, JwtProvider.class})
@TestPropertySource(properties = "jwt.secret=test-secret-for-crew-controller-0123456789")
class CrewControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtProvider jwtProvider;

    @MockitoBean
    private CrewService crewService;

    private String bearer() {
        return "Bearer " + jwtProvider.createAccessToken(103L);
    }

    @Test
    void 토큰_없이_모임_목록을_조회하면_비로그인으로_조회한다() throws Exception {
        // 모임 목록은 코스 상세("이 코스에서 모집중")에서 비로그인에게도 보여줘서 로그인 없이 허용
        // 비로그인이면 memberId 자리에 null 이 들어감
        given(crewService.getCrews(null, null, null, null, null, null, CrewSort.START_ASC, true, 0, 10, null, null))
                .willReturn(new CrewListResponse(List.of(), List.of(), 0, 10, 0, false));

        mockMvc.perform(get("/api/crews/crewsList"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
        verify(crewService).getCrews(null, null, null, null, null, null, CrewSort.START_ASC, true, 0, 10, null, null);
    }

    @Test
    void 파라미터_없이_조회하면_기본값으로_서비스를_부른다() throws Exception {
        CrewSummaryResponse crew = new CrewSummaryResponse(101L, 12L, "여의도 고구마 런", "여의도 한강공원 순환 코스",
                null, "영등포구", LocalDateTime.of(2026, 10, 25, 7, 30), 60, 4, 4, "05:30", true,
                RecruitmentStatus.FULL, false, null);
        CrewSummaryResponse mine = new CrewSummaryResponse(102L, 12L, "여의도 고구마 런", "여의도 한강공원 순환 코스",
                null, "영등포구", LocalDateTime.of(2026, 10, 25, 7, 0), null, 4, 2, null, false,
                RecruitmentStatus.CLOSED, true, null);
        given(crewService.getCrews(103L, null, null, null, null, null, CrewSort.START_ASC, true, 0, 10, null, null))
                .willReturn(new CrewListResponse(List.of(crew), List.of(mine), 0, 10, 1, false));

        mockMvc.perform(get("/api/crews/crewsList").header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.crews[0].crewId").value(101))
                .andExpect(jsonPath("$.data.crews[0].crewDate").value("2026-10-25T07:30:00"))
                .andExpect(jsonPath("$.data.crews[0].goalPace").value("05:30"))
                .andExpect(jsonPath("$.data.crews[0].hasBlockedParticipant").value(true))
                .andExpect(jsonPath("$.data.crews[0].recruitmentStatus").value("FULL"))
                .andExpect(jsonPath("$.data.crews[0].joined").value(false))
                .andExpect(jsonPath("$.data.myCrews[0].crewId").value(102))
                .andExpect(jsonPath("$.data.myCrews[0].recruitmentStatus").value("CLOSED"))
                .andExpect(jsonPath("$.data.myCrews[0].joined").value(true))
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.hasNext").value(false));
    }

    @Test
    void 모든_파라미터를_변환해서_넘긴다() throws Exception {
        given(crewService.getCrews(any(), any(), any(), any(), any(), any(), any(), anyBoolean(), anyInt(), anyInt(), any(), any()))
                .willReturn(new CrewListResponse(List.of(), List.of(), 1, 5, 0, false));

        mockMvc.perform(get("/api/crews/crewsList").header(HttpHeaders.AUTHORIZATION, bearer())
                        .param("courseId", "12").param("locationCode", "11680").param("keyword", "고구마")
                        .param("date", "2026-10-25").param("startAfter", "2026-10-25T18:00:00")
                        .param("sort", "START_DESC").param("includeFull", "false")
                        .param("page", "1").param("size", "5"))
                .andExpect(status().isOk());

        verify(crewService).getCrews(103L, 12L, "11680", "고구마", LocalDate.of(2026, 10, 25),
                LocalDateTime.of(2026, 10, 25, 18, 0), CrewSort.START_DESC, false, 1, 5, null, null);
    }

    @Test
    void 거리순이면_내_위치를_넘기고_거리를_응답한다() throws Exception {
        CrewSummaryResponse crew = new CrewSummaryResponse(101L, 12L, "여의도 고구마 런", "여의도 한강공원 순환 코스",
                null, "영등포구", LocalDateTime.of(2026, 10, 25, 7, 30), null, 4, 2, null, false,
                RecruitmentStatus.RECRUITING, false, 1234);
        given(crewService.getCrews(103L, null, null, null, null, null, CrewSort.DISTANCE, true, 0, 10, 37.526, 126.934))
                .willReturn(new CrewListResponse(List.of(crew), List.of(), 0, 10, 1, false));

        mockMvc.perform(get("/api/crews/crewsList").header(HttpHeaders.AUTHORIZATION, bearer())
                        .param("sort", "DISTANCE").param("latitude", "37.526").param("longitude", "126.934"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.crews[0].distanceMeters").value(1234));
    }

    @Test
    void 허용되지_않은_정렬값이면_400() throws Exception {
        mockMvc.perform(get("/api/crews/crewsList").header(HttpHeaders.AUTHORIZATION, bearer()).param("sort", "LATEST"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void 날짜_형식이_틀리면_400() throws Exception {
        mockMvc.perform(get("/api/crews/crewsList").header(HttpHeaders.AUTHORIZATION, bearer()).param("date", "2026/10/25"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/crews/crewsList").header(HttpHeaders.AUTHORIZATION, bearer()).param("startAfter", "2026-10-25 18:00"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 토큰_없이_대기화면을_조회하면_401() throws Exception {
        mockMvc.perform(get("/api/crews/101/waiting-room"))
                .andExpect(status().isUnauthorized());
        verify(crewService, never()).getWaitingRoom(any(), any());
    }

    private static CrewWaitingRoomResponse waitingRoom(int confirmMinutes, LocalDateTime confirmDeadline) {
        return new CrewWaitingRoomResponse(
                LocalDateTime.of(2026, 10, 24, 18, 12, 10),
                new CrewWaitingRoomResponse.CrewInfo(101L, "석촌호수 한 바퀴", LocalDateTime.of(2026, 10, 24, 19, 0),
                        confirmDeadline, confirmMinutes, null, 4, 1, null, RecruitmentStatus.RECRUITING),
                new CrewWaitingRoomResponse.CourseInfo(12L, "석촌호수 순환 코스", 2600, "https://cdn.test/12.png"),
                List.of(new CrewWaitingRoomResponse.ParticipantInfo("가벼운 토끼", true, true, false, 95)));
    }

    @Test
    void 대기화면을_명세의_JSON_모양으로_응답한다() throws Exception {
        CrewWaitingRoomResponse response = waitingRoom(30, LocalDateTime.of(2026, 10, 24, 18, 30));
        given(crewService.getWaitingRoom(101L, 103L)).willReturn(response);

        mockMvc.perform(get("/api/crews/101/waiting-room").header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.serverTime").value("2026-10-24T18:12:10"))
                .andExpect(jsonPath("$.data.crew.crewDate").value("2026-10-24T19:00:00"))
                .andExpect(jsonPath("$.data.crew.confirmDeadline").value("2026-10-24T18:30:00"))
                .andExpect(jsonPath("$.data.crew.confirmMinutes").value(30))
                .andExpect(jsonPath("$.data.crew.mannerLimit").doesNotExist())
                .andExpect(jsonPath("$.data.crew.recruitmentStatus").value("RECRUITING"))
                .andExpect(jsonPath("$.data.course.thumbnailUrl").value("https://cdn.test/12.png"))
                .andExpect(jsonPath("$.data.participants[0].nickname").value("가벼운 토끼"))
                .andExpect(jsonPath("$.data.participants[0].isHost").value(true))
                .andExpect(jsonPath("$.data.participants[0].isMe").value(true))
                .andExpect(jsonPath("$.data.participants[0].isBlocked").value(false))
                .andExpect(jsonPath("$.data.participants[0].mannerScore").value(95));
    }

    @Test
    void 참가자가_아니면_403_메시지를_그대로_준다() throws Exception {
        given(crewService.getWaitingRoom(101L, 103L)).willThrow(new ForbiddenException("NOT_CREW_PARTICIPANT"));

        mockMvc.perform(get("/api/crews/101/waiting-room").header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.message").value("NOT_CREW_PARTICIPANT"));
    }

    private MockHttpServletRequestBuilder changeConfirmMinutes(String body) {
        return patch("/api/crews/101/confirm-minutes").header(HttpHeaders.AUTHORIZATION, bearer())
                .contentType(MediaType.APPLICATION_JSON).content(body);
    }

    @Test
    void 참가확정시간을_바꾸면_대기화면_모양으로_응답한다() throws Exception {
        given(crewService.changeConfirmMinutes(101L, 103L, 10))
                .willReturn(waitingRoom(10, LocalDateTime.of(2026, 10, 24, 18, 50)));

        mockMvc.perform(changeConfirmMinutes("{\"confirmMinutes\": 10}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.crew.confirmMinutes").value(10))
                .andExpect(jsonPath("$.data.crew.confirmDeadline").value("2026-10-24T18:50:00"));
    }

    @Test
    void 참가확정시간이_비었거나_5분_미만_30분_초과면_400() throws Exception {
        for (String body : List.of("{}", "{\"confirmMinutes\": 0}", "{\"confirmMinutes\": 35}")) {
            mockMvc.perform(changeConfirmMinutes(body))
                    .andExpect(status().isBadRequest());
        }
        verify(crewService, never()).changeConfirmMinutes(any(), any(), any());
    }

    @Test
    void 토큰_없이_참가확정시간을_바꾸면_401() throws Exception {
        mockMvc.perform(patch("/api/crews/101/confirm-minutes")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"confirmMinutes\": 10}"))
                .andExpect(status().isUnauthorized());
        verify(crewService, never()).changeConfirmMinutes(any(), any(), any());
    }
}
