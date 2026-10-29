package com.runb.api.modules.inquiry.controller;

import com.runb.api.config.SecurityConfig;
import com.runb.api.exception.ForbiddenException;
import com.runb.api.global.security.JwtProvider;
import com.runb.api.modules.inquiry.dto.InquiryAnswerRequest;
import com.runb.api.modules.inquiry.dto.InquiryAnswerResponse;
import com.runb.api.modules.inquiry.entity.InquiryStatus;
import com.runb.api.modules.inquiry.service.InquiryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdminInquiryController.class)
@Import(SecurityConfig.class)
class AdminInquiryControllerTest {

    private static final String BEARER = "Bearer access-token";
    private static final String ANSWER = "확인 결과 일시적인 오류였습니다.";
    private static final String BODY = "{\"answer\":\"" + ANSWER + "\"}";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private InquiryService inquiryService;

    // SecurityConfig 의 JWT 필터가 쓰는 빈. 토큰 → 회원 id 를 정해 준다.
    @MockitoBean
    private JwtProvider jwtProvider;

    @BeforeEach
    void setUp() {
        when(jwtProvider.parseAccessToken("access-token")).thenReturn(1L);
    }

    @Test
    void 답변을_저장하면_200_이고_토큰의_회원_id_로_요청한다() throws Exception {
        when(inquiryService.answerInquiry(1L, 31L, new InquiryAnswerRequest(ANSWER)))
                .thenReturn(new InquiryAnswerResponse(31L, InquiryStatus.ANSWERED, ANSWER));

        mockMvc.perform(put("/api/admin/inquiries/31/answer")
                        .header(HttpHeaders.AUTHORIZATION, BEARER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.inquiryId").value(31))
                .andExpect(jsonPath("$.data.status").value("ANSWERED"))
                .andExpect(jsonPath("$.data.answer").value(ANSWER));
    }

    @Test
    void 관리자가_아니면_403() throws Exception {
        when(inquiryService.answerInquiry(1L, 31L, new InquiryAnswerRequest(ANSWER)))
                .thenThrow(new ForbiddenException("관리자 권한이 없습니다."));

        mockMvc.perform(put("/api/admin/inquiries/31/answer")
                        .header(HttpHeaders.AUTHORIZATION, BEARER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("관리자 권한이 없습니다."));
    }

    @Test
    void 토큰이_없으면_401() throws Exception {
        mockMvc.perform(put("/api/admin/inquiries/31/answer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isUnauthorized());
        verify(inquiryService, never()).answerInquiry(anyLong(), anyLong(), any());
    }

    @Test
    void 답변이_비었으면_400() throws Exception {
        mockMvc.perform(put("/api/admin/inquiries/31/answer")
                        .header(HttpHeaders.AUTHORIZATION, BEARER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\" \"}"))
                .andExpect(status().isBadRequest());
        verify(inquiryService, never()).answerInquiry(anyLong(), anyLong(), any());
    }
}
