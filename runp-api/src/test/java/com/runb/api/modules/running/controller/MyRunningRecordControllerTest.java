package com.runb.api.modules.running.controller;

import com.runb.api.config.SecurityConfig;
import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.ConflictException;
import com.runb.api.exception.ForbiddenException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.global.security.JwtProvider;
import com.runb.api.modules.running.dto.ActiveRunningRecordResponse;
import com.runb.api.modules.running.dto.MyRunningRecordListResponse;
import com.runb.api.modules.running.dto.MyRunningRecordResponse;
import com.runb.api.modules.running.entity.CompletionStatus;
import com.runb.api.modules.running.service.RunningRecordService;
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
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(MyRunningRecordController.class)
@Import(SecurityConfig.class)
class MyRunningRecordControllerTest {

    private static final String ACCESS_TOKEN = "access";
    private static final Long MEMBER_ID = 7L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RunningRecordService runningRecordService;

    // SecurityConfig 의 JWT 필터가 쓰는 빈. ACCESS_TOKEN 을 MEMBER_ID 로 풀어주도록 정해 둔다
    @MockitoBean
    private JwtProvider jwtProvider;

    @BeforeEach
    void setUp() {
        when(jwtProvider.parseAccessToken(ACCESS_TOKEN)).thenReturn(MEMBER_ID);
    }

    @Test
    void 토큰의_회원이_달린_기록을_200으로_돌려준다() throws Exception {
        MyRunningRecordResponse record = new MyRunningRecordResponse(
                41L, 3L, "망원 한강 코스", "https://cdn.test/course/thumb/a.png",
                OffsetDateTime.parse("2026-10-12T07:00:00+09:00"),
                5230, 1830, 350, CompletionStatus.COMPLETED);
        when(runningRecordService.getMyRunningRecords(MEMBER_ID, null, 10))
                .thenReturn(new MyRunningRecordListResponse(List.of(record), false, null, 1));

        mockMvc.perform(get("/api/members/me/running-records").header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.runningRecords[0].runningRecordId").value(41))
                .andExpect(jsonPath("$.data.runningRecords[0].courseId").value(3))
                .andExpect(jsonPath("$.data.runningRecords[0].courseName").value("망원 한강 코스"))
                .andExpect(jsonPath("$.data.runningRecords[0].courseThumbnail").value("https://cdn.test/course/thumb/a.png"))
                .andExpect(jsonPath("$.data.runningRecords[0].distanceMeters").value(5230))
                .andExpect(jsonPath("$.data.runningRecords[0].elapsedSeconds").value(1830))
                .andExpect(jsonPath("$.data.runningRecords[0].averagePaceSeconds").value(350))
                .andExpect(jsonPath("$.data.runningRecords[0].completionStatus").value("COMPLETED"))
                .andExpect(jsonPath("$.data.hasNext").value(false))
                .andExpect(jsonPath("$.data.totalCount").value(1));
    }

    @Test
    void cursor_와_size_를_서비스에_그대로_넘긴다() throws Exception {
        when(runningRecordService.getMyRunningRecords(MEMBER_ID, 41L, 5))
                .thenReturn(new MyRunningRecordListResponse(List.of(), false, null, 0));

        mockMvc.perform(get("/api/members/me/running-records?cursor=41&size=5")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isOk());
        verify(runningRecordService).getMyRunningRecords(MEMBER_ID, 41L, 5);
    }

    @Test
    void 토큰_없이_조회하면_401() throws Exception {
        mockMvc.perform(get("/api/members/me/running-records"))
                .andExpect(status().isUnauthorized());
        verify(runningRecordService, never()).getMyRunningRecords(any(), any(), anyInt());
    }

    @Test
    void size_가_범위를_벗어나면_400() throws Exception {
        when(runningRecordService.getMyRunningRecords(MEMBER_ID, null, 100))
                .thenThrow(new BadRequestException("INVALID_PAGE_SIZE"));

        mockMvc.perform(get("/api/members/me/running-records?size=100")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("INVALID_PAGE_SIZE"));
    }

    @Test
    void 진행_중_기록을_200으로_돌려준다() throws Exception {
        when(runningRecordService.getActiveRunningRecord(MEMBER_ID)).thenReturn(new ActiveRunningRecordResponse(
                55L, 102L, 3L, "망원 한강 코스",
                OffsetDateTime.parse("2026-11-03T07:02:00+09:00"), OffsetDateTime.parse("2026-11-03T11:00:00+09:00")));

        mockMvc.perform(get("/api/members/me/running-records/active").header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.runningRecordId").value(55))
                .andExpect(jsonPath("$.data.crewId").value(102))
                .andExpect(jsonPath("$.data.courseId").value(3))
                .andExpect(jsonPath("$.data.courseName").value("망원 한강 코스"))
                .andExpect(jsonPath("$.data.startedAt").value("2026-11-03T07:02:00+09:00"))
                .andExpect(jsonPath("$.data.finishDeadlineAt").value("2026-11-03T11:00:00+09:00"));
    }

    @Test
    void 진행_중_기록이_없으면_data_는_null() throws Exception {
        when(runningRecordService.getActiveRunningRecord(MEMBER_ID)).thenReturn(null);

        mockMvc.perform(get("/api/members/me/running-records/active").header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void 토큰_없이_진행_중_기록을_조회하거나_포기하면_401() throws Exception {
        mockMvc.perform(get("/api/members/me/running-records/active")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/members/me/running-records/55/abandon")).andExpect(status().isUnauthorized());
        verify(runningRecordService, never()).getActiveRunningRecord(any());
        verify(runningRecordService, never()).abandon(any(), any());
    }

    @Test
    void 진행_중_기록을_포기하면_204() throws Exception {
        mockMvc.perform(post("/api/members/me/running-records/55/abandon").header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isNoContent());
        verify(runningRecordService).abandon(55L, MEMBER_ID);
    }

    @Test
    void 포기_실패는_에러_코드로_알려준다() throws Exception {
        doThrow(new NotFoundException("RUNNING_RECORD_NOT_FOUND")).when(runningRecordService).abandon(1L, MEMBER_ID);
        doThrow(new ForbiddenException("NOT_MY_RUNNING_RECORD")).when(runningRecordService).abandon(2L, MEMBER_ID);
        doThrow(new ConflictException("RUNNING_ALREADY_FINISHED")).when(runningRecordService).abandon(3L, MEMBER_ID);

        mockMvc.perform(post("/api/members/me/running-records/1/abandon").header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value("RUNNING_RECORD_NOT_FOUND"));
        mockMvc.perform(post("/api/members/me/running-records/2/abandon").header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value("NOT_MY_RUNNING_RECORD"));
        mockMvc.perform(post("/api/members/me/running-records/3/abandon").header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("RUNNING_ALREADY_FINISHED"));
    }
}
