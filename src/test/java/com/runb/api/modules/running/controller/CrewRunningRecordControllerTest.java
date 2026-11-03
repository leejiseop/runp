package com.runb.api.modules.running.controller;

import com.runb.api.config.SecurityConfig;
import com.runb.api.exception.ConflictException;
import com.runb.api.exception.ForbiddenException;
import com.runb.api.global.dto.CoordinateResponse;
import com.runb.api.global.security.JwtProvider;
import com.runb.api.modules.mannerscore.dto.MannerEvaluation;
import com.runb.api.modules.mannerscore.dto.MannerEvaluationCooldownResponse;
import com.runb.api.modules.running.dto.RunningCourseAreaResponse;
import com.runb.api.modules.running.dto.RunningFinishResponse;
import com.runb.api.modules.running.dto.RunningReadyResponse;
import com.runb.api.modules.running.dto.RunningStartResponse;
import com.runb.api.modules.running.dto.TeammateBlockResponse;
import com.runb.api.modules.running.dto.TeammateEvaluationResponse;
import com.runb.api.modules.running.dto.TeammateResponse;
import com.runb.api.modules.running.entity.CompletionStatus;
import com.runb.api.modules.running.service.RunningCourseAreaService;
import com.runb.api.modules.running.service.RunningRecordService;
import com.runb.api.modules.running.service.RunningTeammateService;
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

import java.time.OffsetDateTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CrewRunningRecordController.class)
@Import({SecurityConfig.class, JwtProvider.class})
@TestPropertySource(properties = "jwt.secret=test-secret-for-running-controller-0123456789")
class CrewRunningRecordControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtProvider jwtProvider;

    @MockitoBean
    private RunningRecordService runningRecordService;

    @MockitoBean
    private RunningTeammateService runningTeammateService;

    @MockitoBean
    private RunningCourseAreaService runningCourseAreaService;

    private static final String TARGET_KEY = "Ab3_dE5fGh7iJk9lMn1oPq";

    @Test
    void access_token_의_회원_id_로_완주_판정_범위를_조회한다() throws Exception {
        List<CoordinateResponse> outer = List.of(new CoordinateResponse(37.51, 127.10), new CoordinateResponse(37.52, 127.10),
                new CoordinateResponse(37.52, 127.11), new CoordinateResponse(37.51, 127.10));
        when(runningCourseAreaService.getCourseArea(102L, 101L))
                .thenReturn(new RunningCourseAreaResponse(15, List.of(new RunningCourseAreaResponse.Area(outer, List.of()))));

        mockMvc.perform(get("/api/crews/102/running-records/course-area")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(101L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.bufferMeters").value(15.0))
                .andExpect(jsonPath("$.data.areas[0].outer.length()").value(4))
                .andExpect(jsonPath("$.data.areas[0].outer[1].latitude").value(37.52))
                .andExpect(jsonPath("$.data.areas[0].holes.length()").value(0));
    }

    @Test
    void 토큰_없이_완주_판정_범위를_조회하면_401_JSON() throws Exception {
        mockMvc.perform(get("/api/crews/102/running-records/course-area"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
        verify(runningCourseAreaService, never()).getCourseArea(anyLong(), anyLong());
    }

    @Test
    void 토큰_없이_팀원_목록을_조회하면_401_JSON() throws Exception {
        mockMvc.perform(get("/api/crews/102/running-records/teammates"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
        verify(runningTeammateService, never()).getTeammates(anyLong(), anyLong());
    }

    @Test
    void 팀원_목록은_익명_키와_닉네임만_주고_회원_id는_없다() throws Exception {
        when(runningTeammateService.getTeammates(102L, 101L)).thenReturn(List.of(
                new TeammateResponse(TARGET_KEY, "느긋한 거북", true, MannerEvaluation.LIKE, LocalDateTime.of(2026, 11, 15, 9, 0), false),
                new TeammateResponse("Zz9_yY8xXw7vVu6tTs5rRq", "쉬어가는 표범", false, null, null, true)));

        mockMvc.perform(get("/api/crews/102/running-records/teammates")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(101L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].targetKey").value(TARGET_KEY))
                .andExpect(jsonPath("$.data[0].nickname").value("느긋한 거북"))
                .andExpect(jsonPath("$.data[0].finished").value(true))
                .andExpect(jsonPath("$.data[0].myEvaluation").value("LIKE"))
                .andExpect(jsonPath("$.data[0].nextEvaluableAt").value("2026-11-15T09:00:00"))
                .andExpect(jsonPath("$.data[1].finished").value(false))
                .andExpect(jsonPath("$.data[0].isBlocked").value(false))
                .andExpect(jsonPath("$.data[1].isBlocked").value(true))
                .andExpect(jsonPath("$.data[0].memberId").doesNotExist())
                .andExpect(jsonPath("$.data[0].targetParticipantId").doesNotExist())
                .andExpect(jsonPath("$.data[1].memberId").doesNotExist());
    }

    @Test
    void 동료를_차단하면_201_과_키만_돌려준다() throws Exception {
        when(runningTeammateService.block(102L, 101L, TARGET_KEY)).thenReturn(new TeammateBlockResponse(TARGET_KEY, true));

        mockMvc.perform(post("/api/crews/102/running-records/teammates/" + TARGET_KEY + "/block")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(101L)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(201))
                .andExpect(jsonPath("$.data.targetKey").value(TARGET_KEY))
                .andExpect(jsonPath("$.data.blocked").value(true))
                .andExpect(jsonPath("$.data.memberId").doesNotExist())
                .andExpect(jsonPath("$.data.blockedId").doesNotExist());
    }

    @Test
    void 이미_차단_중이면_409_ALREADY_BLOCKED() throws Exception {
        when(runningTeammateService.block(102L, 101L, TARGET_KEY)).thenThrow(new ConflictException("ALREADY_BLOCKED"));

        mockMvc.perform(post("/api/crews/102/running-records/teammates/" + TARGET_KEY + "/block")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(101L)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("ALREADY_BLOCKED"));
    }

    @Test
    void 동료_차단을_해제하면_204_본문_없음() throws Exception {
        mockMvc.perform(delete("/api/crews/102/running-records/teammates/" + TARGET_KEY + "/block")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(101L)))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
        verify(runningTeammateService).unblock(102L, 101L, TARGET_KEY);
    }

    @Test
    void 토큰_없이_차단하거나_해제하면_401_JSON() throws Exception {
        mockMvc.perform(post("/api/crews/102/running-records/teammates/" + TARGET_KEY + "/block"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
        mockMvc.perform(delete("/api/crews/102/running-records/teammates/" + TARGET_KEY + "/block"))
                .andExpect(status().isUnauthorized());
        verify(runningTeammateService, never()).block(anyLong(), anyLong(), any());
        verify(runningTeammateService, never()).unblock(anyLong(), anyLong(), any());
    }

    @Test
    void 팀원_평가는_201이고_응답에_회원_id가_없다() throws Exception {
        when(runningTeammateService.evaluate(102L, 101L, TARGET_KEY, MannerEvaluation.DISLIKE))
                .thenReturn(new TeammateEvaluationResponse(TARGET_KEY, MannerEvaluation.DISLIKE, LocalDateTime.of(2026, 11, 15, 9, 0)));

        mockMvc.perform(post("/api/crews/102/running-records/teammates/" + TARGET_KEY + "/evaluation")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(101L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "evaluation": "DISLIKE" }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(201))
                .andExpect(jsonPath("$.data.targetKey").value(TARGET_KEY))
                .andExpect(jsonPath("$.data.evaluation").value("DISLIKE"))
                .andExpect(jsonPath("$.data.nextEvaluableAt").value("2026-11-15T09:00:00"))
                .andExpect(jsonPath("$.data.targetParticipantId").doesNotExist())
                .andExpect(jsonPath("$.data.memberId").doesNotExist());
    }

    @Test
    void 평가_값이_LIKE_DISLIKE가_아니면_400() throws Exception {
        mockMvc.perform(post("/api/crews/102/running-records/teammates/" + TARGET_KEY + "/evaluation")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(101L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "evaluation": "GOOD" }
                                """))
                .andExpect(status().isBadRequest());
        verify(runningTeammateService, never()).evaluate(anyLong(), anyLong(), any(), any());
    }

    @Test
    void 이미_평가한_팀원이면_409와_다시_평가할_수_있는_시각을_그대로_준다() throws Exception {
        when(runningTeammateService.evaluate(102L, 101L, TARGET_KEY, MannerEvaluation.LIKE))
                .thenThrow(new ConflictException("2주 안에 이미 평가한 상대입니다.",
                        new MannerEvaluationCooldownResponse(LocalDateTime.of(2026, 11, 15, 9, 0))));

        mockMvc.perform(post("/api/crews/102/running-records/teammates/" + TARGET_KEY + "/evaluation")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(101L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "evaluation": "LIKE" }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.data.nextEvaluableAt").value("2026-11-15T09:00:00"));
    }

    private static final String START_BODY = """
            { "latitude": 37.510, "longitude": 127.100, "startLatitude": 37.510, "startLongitude": 127.100 }
            """;

    @Test
    void 토큰_없이_러닝을_시작하면_401_JSON() throws Exception {
        mockMvc.perform(post("/api/crews/102/running-records/start")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(START_BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
        verify(runningRecordService, never()).start(anyLong(), anyLong(), any());
    }

    @Test
    void access_token_의_회원_id_로_러닝을_시작한다() throws Exception {
        OffsetDateTime now = OffsetDateTime.now();
        when(runningRecordService.start(eq(102L), eq(101L), any()))
                .thenReturn(new RunningStartResponse(1L, 102L, now, now.plusHours(4), 0L));

        mockMvc.perform(post("/api/crews/102/running-records/start")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(101L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(START_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.runningRecordId").value(1));
        verify(runningRecordService).start(eq(102L), eq(101L), any());
    }

    @Test
    void 출발지_좌표_없이_시작해도_검증에_걸리지_않는다() throws Exception {
        // 출발지는 모임에서 읽으므로 startLatitude·startLongitude 는 필수가 아니다 (하위 호환으로 받기만 함)
        OffsetDateTime now = OffsetDateTime.now();
        when(runningRecordService.start(eq(102L), eq(101L), any()))
                .thenReturn(new RunningStartResponse(1L, 102L, now, now.plusHours(4), 0L));

        mockMvc.perform(post("/api/crews/102/running-records/start")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(101L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "latitude": 37.510, "longitude": 127.100 }
                                """))
                .andExpect(status().isCreated());
    }

    @Test
    void 도착지_좌표_없이_종료해도_검증에_걸리지_않는다() throws Exception {
        OffsetDateTime now = OffsetDateTime.now();
        when(runningRecordService.finish(eq(102L), eq(5L), eq(101L), any()))
                .thenReturn(new RunningFinishResponse(true, 5L, 102L, now.minusMinutes(30), now,
                        1800, 5000, 360, CompletionStatus.COMPLETED, 0L));

        mockMvc.perform(post("/api/crews/102/running-records/5/finish")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(101L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "latitude": 37.520, "longitude": 127.100, "elapsedSeconds": 1800, "distanceMeters": 5000,
                                  "path": [ { "latitude": 37.510, "longitude": 127.100 }, { "latitude": 37.520, "longitude": 127.100 } ] }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.completionStatus").value("COMPLETED"));
    }

    @Test
    void 토큰_없이_준비_정보를_조회하면_401_JSON() throws Exception {
        mockMvc.perform(get("/api/crews/102/running-records/ready"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
        verify(runningRecordService, never()).getReady(anyLong(), anyLong());
    }

    @Test
    void access_token_의_회원_id_로_준비_정보를_조회한다() throws Exception {
        OffsetDateTime startAt = OffsetDateTime.parse("2026-11-01T07:00:00+09:00");
        when(runningRecordService.getReady(102L, 101L))
                .thenReturn(new RunningReadyResponse(102L, 7L, startAt, startAt.minusMinutes(5), startAt.plusHours(4),
                        new CoordinateResponse(37.510, 127.100), new CoordinateResponse(37.520, 127.100),
                        15, 15, startAt.minusMinutes(10), "달리는 치타"));

        mockMvc.perform(get("/api/crews/102/running-records/ready")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(101L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.crewId").value(102))
                .andExpect(jsonPath("$.data.courseId").value(7))
                .andExpect(jsonPath("$.data.startAt").value("2026-11-01T07:00:00+09:00"))
                .andExpect(jsonPath("$.data.startOpensAt").value("2026-11-01T06:55:00+09:00"))
                .andExpect(jsonPath("$.data.finishDeadlineAt").value("2026-11-01T11:00:00+09:00"))
                .andExpect(jsonPath("$.data.startPoint.latitude").value(37.510))
                .andExpect(jsonPath("$.data.startPoint.longitude").value(127.100))
                .andExpect(jsonPath("$.data.endPoint.latitude").value(37.520))
                .andExpect(jsonPath("$.data.endPoint.longitude").value(127.100))
                .andExpect(jsonPath("$.data.allowedRadiusMeters").value(15.0))
                .andExpect(jsonPath("$.data.finishRadiusMeters").value(15.0))
                .andExpect(jsonPath("$.data.serverTime").value("2026-11-01T06:50:00+09:00"))
                .andExpect(jsonPath("$.data.myNickname").value("달리는 치타"));
    }

    @Test
    void 참가자가_아니면_준비_정보는_403() throws Exception {
        when(runningRecordService.getReady(102L, 101L))
                .thenThrow(new ForbiddenException("모임 참가자만 이용할 수 있습니다."));

        mockMvc.perform(get("/api/crews/102/running-records/ready")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(101L)))
                .andExpect(status().isForbidden());
    }

    @Test
    void 경로_없이_종료하면_400() throws Exception {
        // path 필수 규칙(parksy551188 님)은 그대로
        mockMvc.perform(post("/api/crews/102/running-records/5/finish")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(101L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "latitude": 37.520, "longitude": 127.100, "elapsedSeconds": 1800, "distanceMeters": 5000 }
                                """))
                .andExpect(status().isBadRequest());
        verify(runningRecordService, never()).finish(anyLong(), anyLong(), anyLong(), any());
    }
}
