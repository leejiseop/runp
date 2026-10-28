package com.runb.api.modules.member.controller;

import com.runb.api.config.SecurityConfig;
import com.runb.api.exception.NotFoundException;
import com.runb.api.global.security.JwtProvider;
import com.runb.api.modules.member.dto.MemberBlockListResponse;
import com.runb.api.modules.member.dto.MemberBlockResponse;
import com.runb.api.modules.member.service.MemberBlockService;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(MemberBlockController.class)
@Import(SecurityConfig.class)
class MemberBlockControllerTest {

    private static final String BEARER = "Bearer access-token";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MemberBlockService memberBlockService;

    // SecurityConfig 의 JWT 필터가 쓰는 빈. 토큰 → 회원 id 를 정해 준다.
    @MockitoBean
    private JwtProvider jwtProvider;

    @BeforeEach
    void setUp() {
        when(jwtProvider.parseAccessToken("access-token")).thenReturn(7L);
    }

    @Test
    void 로그인한_회원의_차단_목록을_200으로_돌려준다() throws Exception {
        OffsetDateTime ranAt = OffsetDateTime.parse("2026-10-12T07:00:00+09:00");
        when(memberBlockService.getBlocks(7L, null, 20)).thenReturn(new MemberBlockListResponse(
                List.of(new MemberBlockResponse(5L, "달리는 치타", 3L, "망원 한강 코스", ranAt, ranAt.plusHours(2))),
                false,
                null
        ));

        mockMvc.perform(get("/api/members/me/blocks").header(HttpHeaders.AUTHORIZATION, BEARER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.blocks[0].blockId").value(5))
                .andExpect(jsonPath("$.data.blocks[0].nickname").value("달리는 치타"))
                .andExpect(jsonPath("$.data.blocks[0].courseName").value("망원 한강 코스"))
                .andExpect(jsonPath("$.data.hasNext").value(false));
    }

    @Test
    void cursor_와_size_를_넘기면_서비스에_그대로_전달한다() throws Exception {
        when(memberBlockService.getBlocks(7L, 9L, 5)).thenReturn(new MemberBlockListResponse(List.of(), false, null));

        mockMvc.perform(get("/api/members/me/blocks?cursor=9&size=5").header(HttpHeaders.AUTHORIZATION, BEARER))
                .andExpect(status().isOk());
        verify(memberBlockService).getBlocks(7L, 9L, 5);
    }

    @Test
    void 토큰_없이_조회하면_401() throws Exception {
        mockMvc.perform(get("/api/members/me/blocks"))
                .andExpect(status().isUnauthorized());
        verify(memberBlockService, never()).getBlocks(any(), any(), anyInt());
    }

    @Test
    void 차단을_해제하면_204_이고_토큰의_회원_id_로_해제한다() throws Exception {
        mockMvc.perform(delete("/api/members/me/blocks/5").header(HttpHeaders.AUTHORIZATION, BEARER))
                .andExpect(status().isNoContent());
        verify(memberBlockService).unblock(7L, 5L);
    }

    @Test
    void 내_차단이_아니면_404() throws Exception {
        doThrow(new NotFoundException("차단 내역을 찾을 수 없습니다.")).when(memberBlockService).unblock(7L, 99L);

        mockMvc.perform(delete("/api/members/me/blocks/99").header(HttpHeaders.AUTHORIZATION, BEARER))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("차단 내역을 찾을 수 없습니다."));
    }
}
