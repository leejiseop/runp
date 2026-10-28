package com.runb.api.modules.mannerscore.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.runb.api.config.SecurityConfig;
import com.runb.api.exception.ConflictException;
import com.runb.api.global.security.JwtProvider;
import com.runb.api.modules.mannerscore.dto.MannerEvaluationCooldownResponse;
import com.runb.api.modules.mannerscore.dto.MannerEvaluationResponse;
import com.runb.api.modules.mannerscore.service.MannerscoreVoteService;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 매너 평가 API 응답(JSON) 모양 확인. 시각은 +09:00 없이 한국 시간으로 내려가야 한다
 */
@WebMvcTest(MannerscoreVoteController.class)
@Import(SecurityConfig.class)
class MannerscoreVoteControllerTest {

    private static final String ACCESS_TOKEN = "access";
    private static final Long MEMBER_ID = 7L;

    private static final String BODY = """
            {
              "targetParticipantId": 1201,
              "evaluation": "LIKE"
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MannerscoreVoteService mannerscoreVoteService;

    // SecurityConfig 의 JWT 필터가 쓰는 빈. ACCESS_TOKEN 을 MEMBER_ID 로 풀어주도록 정해 둔다
    @MockitoBean
    private JwtProvider jwtProvider;

    @BeforeEach
    void setUp() {
        when(jwtProvider.parseAccessToken(ACCESS_TOKEN)).thenReturn(MEMBER_ID);
    }

    @Test
    void 평가에_성공하면_201과_재평가_가능시각을_한국_시간으로_준다() throws Exception {
        when(mannerscoreVoteService.evaluate(eq(MEMBER_ID), eq(301L), any())).thenReturn(
                new MannerEvaluationResponse(301L, 1201L, LocalDateTime.of(2026, 11, 4, 18, 30)));

        mockMvc.perform(post("/api/crews/301/manner-evaluations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(201))
                .andExpect(jsonPath("$.data.crewId").value(301))
                .andExpect(jsonPath("$.data.targetParticipantId").value(1201))
                .andExpect(jsonPath("$.data.nextEvaluableAt").value("2026-11-04T18:30:00"));
    }

    @Test
    void 이미_평가한_상대면_409와_안내_문구와_재평가_가능시각을_준다() throws Exception {
        when(mannerscoreVoteService.evaluate(eq(MEMBER_ID), eq(301L), any())).thenThrow(new ConflictException(
                "2주 안에 이미 평가한 상대입니다.",
                new MannerEvaluationCooldownResponse(LocalDateTime.of(2026, 11, 4, 18, 30))));

        mockMvc.perform(post("/api/crews/301/manner-evaluations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409))
                .andExpect(jsonPath("$.message").value("2주 안에 이미 평가한 상대입니다."))
                .andExpect(jsonPath("$.data.nextEvaluableAt").value("2026-11-04T18:30:00"));
    }

    @Test
    void 평가_값이_LIKE_DISLIKE_가_아니면_400() throws Exception {
        mockMvc.perform(post("/api/crews/301/manner-evaluations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "targetParticipantId": 1201, "evaluation": "GOOD" }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 토큰_없이_평가하면_401() throws Exception {
        mockMvc.perform(post("/api/crews/301/manner-evaluations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
        verify(mannerscoreVoteService, never()).evaluate(any(), any(), any());
    }
}
