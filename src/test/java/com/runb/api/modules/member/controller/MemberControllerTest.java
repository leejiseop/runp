package com.runb.api.modules.member.controller;

import com.runb.api.config.SecurityConfig;
import com.runb.api.exception.ConflictException;
import com.runb.api.global.security.JwtProvider;
import com.runb.api.modules.member.dto.MemberSignupResponse;
import com.runb.api.modules.member.service.MemberService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(MemberController.class)
@Import(SecurityConfig.class)
class MemberControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MemberService memberService;

    // SecurityConfig 의 JWT 필터가 쓰는 빈. 회원가입은 토큰 없이 호출하므로 실제로 쓰이지 않는다.
    @MockitoBean
    private JwtProvider jwtProvider;

    private static final String VALID_BODY = """
            {
              "loginId": "runner01",
              "password": "runP@1234",
              "email": "runner@runp.kr",
              "phone": "010-1234-5678",
              "agreedTerms": ["SERVICE", "PRIVACY_COLLECTION", "LOCATION", "PRIVACY_POLICY"]
            }
            """;

    @Test
    void 로그인_없이_회원가입하면_201과_가입한_회원_정보를_돌려준다() throws Exception {
        when(memberService.signup(any())).thenReturn(
                new MemberSignupResponse(1L, "runner01", "runner@runp.kr", OffsetDateTime.now())
        );

        mockMvc.perform(post("/api/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(201))
                .andExpect(jsonPath("$.data.id").value(1))
                .andExpect(jsonPath("$.data.loginId").value("runner01"))
                .andExpect(jsonPath("$.data.password").doesNotExist());
    }

    @Test
    void 비밀번호에_특수문자가_없으면_400() throws Exception {
        String body = VALID_BODY.replace("runP@1234", "runP1234");

        mockMvc.perform(post("/api/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("특수문자")));
        verify(memberService, never()).signup(any());
    }

    @Test
    void 약관_유형이_잘못되면_400() throws Exception {
        String body = VALID_BODY.replace("\"LOCATION\"", "\"UNKNOWN\"");

        mockMvc.perform(post("/api/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
        verify(memberService, never()).signup(any());
    }

    @Test
    void 중복_아이디면_409() throws Exception {
        when(memberService.signup(any())).thenThrow(new ConflictException("이미 사용 중인 아이디입니다."));

        mockMvc.perform(post("/api/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("이미 사용 중인 아이디입니다."));
    }
}
