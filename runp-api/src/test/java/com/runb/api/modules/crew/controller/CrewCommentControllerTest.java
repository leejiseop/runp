package com.runb.api.modules.crew.controller;

import com.runb.api.config.SecurityConfig;
import com.runb.api.global.security.JwtProvider;
import com.runb.api.modules.crew.dto.CrewCommentResponse;
import com.runb.api.modules.crew.dto.CrewCommentSliceResponse;
import com.runb.api.modules.crew.service.CrewCommentService;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CrewCommentController.class)
@Import({SecurityConfig.class, JwtProvider.class})
@TestPropertySource(properties = "jwt.secret=test-secret-for-comment-controller-0123456789")
class CrewCommentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtProvider jwtProvider;

    @MockitoBean
    private CrewCommentService crewCommentService;

    @Test
    void 토큰_없이_댓글을_조회하면_401_JSON() throws Exception {
        mockMvc.perform(get("/api/crews/101/comments"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
        verify(crewCommentService, never()).getComments(any(), any(), any(), any());
    }

    @Test
    void 댓글_목록_응답에_작성자_닉네임_방장여부_mine_작성일시가_들어가고_회원_id는_없다() throws Exception {
        CrewCommentResponse comment = new CrewCommentResponse(
                121L, "출발 10분 늦출게요!", "달리는 치타", true, true,
                OffsetDateTime.of(2026, 10, 30, 21, 10, 0, 0, ZoneOffset.ofHours(9)));
        given(crewCommentService.getComments(101L, 103L, null, null))
                .willReturn(new CrewCommentSliceResponse(List.of(comment), 121L, false));

        mockMvc.perform(get("/api/crews/101/comments")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(103L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.comments[0].commentId").value(121))
                .andExpect(jsonPath("$.data.comments[0].memberId").doesNotExist())
                .andExpect(jsonPath("$.data.comments[0].content").value("출발 10분 늦출게요!"))
                .andExpect(jsonPath("$.data.comments[0].authorNickname").value("달리는 치타"))
                .andExpect(jsonPath("$.data.comments[0].isHost").value(true))
                .andExpect(jsonPath("$.data.comments[0].host").doesNotExist()) // 키가 "host" 로 바뀌지 않는다
                .andExpect(jsonPath("$.data.comments[0].mine").value(true))
                .andExpect(jsonPath("$.data.comments[0].createdAt").value("2026-10-30T21:10:00+09:00"))
                .andExpect(jsonPath("$.data.comments[0].updatedAt").doesNotExist())
                .andExpect(jsonPath("$.data.nextCursor").value(121))
                .andExpect(jsonPath("$.data.hasNext").value(false));
    }

    @Test
    void 방장이_아닌_작성자의_댓글은_isHost_false() throws Exception {
        CrewCommentResponse comment = new CrewCommentResponse(
                122L, "저도 갈게요", "느긋한 거북", false, false, null);
        given(crewCommentService.getComments(101L, 103L, null, null))
                .willReturn(new CrewCommentSliceResponse(List.of(comment), 122L, false));

        mockMvc.perform(get("/api/crews/101/comments")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(103L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.comments[0].isHost").value(false))
                .andExpect(jsonPath("$.data.comments[0].memberId").doesNotExist());
    }

    @Test
    void access_token_의_회원_id_로_댓글을_삭제한다() throws Exception {
        mockMvc.perform(delete("/api/crews/101/comments/5")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(103L)))
                .andExpect(status().isNoContent());
        verify(crewCommentService).deleteComment(101L, 5L, 103L);
    }
}
