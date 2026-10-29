package com.runb.api.modules.mannerscore.controller;

import com.runb.api.config.SecurityConfig;
import com.runb.api.exception.NotFoundException;
import com.runb.api.global.security.JwtProvider;
import com.runb.api.modules.mannerscore.dto.MyMannerscoreResponse;
import com.runb.api.modules.mannerscore.service.MannerscoreService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(MannerscoreController.class)
@Import(SecurityConfig.class)
class MannerscoreControllerTest {

    private static final String ACCESS_TOKEN = "access";
    private static final Long MEMBER_ID = 7L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MannerscoreService mannerscoreService;

    // SecurityConfig 의 JWT 필터가 쓰는 빈. ACCESS_TOKEN 을 MEMBER_ID 로 풀어주도록 정해 둔다
    @MockitoBean
    private JwtProvider jwtProvider;

    @BeforeEach
    void setUp() {
        when(jwtProvider.parseAccessToken(ACCESS_TOKEN)).thenReturn(MEMBER_ID);
    }

    @Test
    void 토큰의_회원_매너점수를_200으로_돌려준다() throws Exception {
        when(mannerscoreService.getMyMannerscore(MEMBER_ID)).thenReturn(new MyMannerscoreResponse(109));

        mockMvc.perform(get("/api/mannerscores/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.score").value(109))
                // 점수 범위는 고정 값이라 프론트 상수로 관리한다 (응답에 넣지 않음)
                .andExpect(jsonPath("$.data.minScore").doesNotExist())
                .andExpect(jsonPath("$.data.maxScore").doesNotExist());
    }

    @Test
    void 토큰_없이_조회하면_401() throws Exception {
        mockMvc.perform(get("/api/mannerscores/me"))
                .andExpect(status().isUnauthorized());
        verify(mannerscoreService, never()).getMyMannerscore(any());
    }

    @Test
    void 탈퇴한_회원이면_404() throws Exception {
        when(mannerscoreService.getMyMannerscore(MEMBER_ID)).thenThrow(new NotFoundException("회원을 찾을 수 없습니다."));

        mockMvc.perform(get("/api/mannerscores/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isNotFound());
    }
}
