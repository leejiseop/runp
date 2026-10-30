package com.runb.api.modules.crew.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.runb.api.config.SecurityConfig;
import com.runb.api.exception.ConflictException;
import com.runb.api.exception.ForbiddenException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.global.security.JwtProvider;
import com.runb.api.modules.crew.dto.CrewJoinResponse;
import com.runb.api.modules.crew.service.CrewParticipantService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(CrewParticipantController.class)
@Import({SecurityConfig.class, JwtProvider.class})
@TestPropertySource(properties = "jwt.secret=test-secret-for-crew-participant-controller-0123456789")
class CrewParticipantControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtProvider jwtProvider;

    @MockitoBean
    private CrewParticipantService crewParticipantService;

    private String bearer() {
        return "Bearer " + jwtProvider.createAccessToken(103L);
    }

    @Test
    void 토큰_없이_참가하면_401() throws Exception {
        mockMvc.perform(post("/api/crews/101/participants"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
        verify(crewParticipantService, never()).join(any(), any());
    }

    @Test
    void 참가하면_201과_닉네임_인원을_내려준다() throws Exception {
        given(crewParticipantService.join(101L, 103L)).willReturn(new CrewJoinResponse(101L, "질주하는 말", 3, 4));

        mockMvc.perform(post("/api/crews/101/participants").header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(201))
                .andExpect(jsonPath("$.message").value("Created"))
                .andExpect(jsonPath("$.data.crewId").value(101))
                .andExpect(jsonPath("$.data.nickname").value("질주하는 말"))
                .andExpect(jsonPath("$.data.currentParticipants").value(3))
                .andExpect(jsonPath("$.data.maxParticipants").value(4));
    }

    @Test
    void 정원이_찼으면_409_CREW_FULL() throws Exception {
        given(crewParticipantService.join(101L, 103L)).willThrow(new ConflictException("CREW_FULL"));

        mockMvc.perform(post("/api/crews/101/participants").header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409))
                .andExpect(jsonPath("$.message").value("CREW_FULL"));
    }

    @Test
    void 매너점수가_낮으면_403_MANNER_SCORE_TOO_LOW() throws Exception {
        given(crewParticipantService.join(101L, 103L)).willThrow(new ForbiddenException("MANNER_SCORE_TOO_LOW"));

        mockMvc.perform(post("/api/crews/101/participants").header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("MANNER_SCORE_TOO_LOW"));
    }

    @Test
    void 토큰_없이_나가면_401() throws Exception {
        mockMvc.perform(delete("/api/crews/101/participants/me"))
                .andExpect(status().isUnauthorized());
        verify(crewParticipantService, never()).leave(any(), any());
    }

    @Test
    void 나가면_204_본문_없음() throws Exception {
        mockMvc.perform(delete("/api/crews/101/participants/me").header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
        verify(crewParticipantService).leave(101L, 103L);
    }

    @Test
    void 없는_모임에서_나가면_404_CREW_NOT_FOUND() throws Exception {
        willThrow(new NotFoundException("CREW_NOT_FOUND")).given(crewParticipantService).leave(101L, 103L);

        mockMvc.perform(delete("/api/crews/101/participants/me").header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("CREW_NOT_FOUND"));
    }
}
