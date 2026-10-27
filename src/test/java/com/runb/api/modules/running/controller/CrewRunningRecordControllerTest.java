package com.runb.api.modules.running.controller;

import com.runb.api.config.SecurityConfig;
import com.runb.api.global.security.JwtProvider;
import com.runb.api.modules.running.dto.RunningStartResponse;
import com.runb.api.modules.running.service.RunningRecordService;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
}
