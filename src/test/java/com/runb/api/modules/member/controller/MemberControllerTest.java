package com.runb.api.modules.member.controller;

import com.runb.api.config.SecurityConfig;
import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.ConflictException;
import com.runb.api.global.security.JwtProvider;
import com.runb.api.modules.member.dto.MemberSignupResponse;
import com.runb.api.modules.member.dto.MemberWithdrawRequest;
import com.runb.api.modules.member.dto.PasswordChangeRequest;
import com.runb.api.modules.member.service.MemberService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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

    // SecurityConfig 의 JWT 필터가 쓰는 빈. 비밀번호 변경 테스트에서는 토큰 → 회원 id 를 정해 준다.
    @MockitoBean
    private JwtProvider jwtProvider;

    private static final String VALID_BODY = """
            {
              "loginId": "runner01",
              "password": "runP@1234",
              "email": "runner@runp.kr",
              "emailVerificationToken": "verified-token",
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
    void 이메일_인증_토큰이_없어도_요청은_서비스로_넘긴다_인증을_켰는지는_서비스가_판단한다() throws Exception {
        String body = VALID_BODY.replace("\"emailVerificationToken\": \"verified-token\",", "");
        when(memberService.signup(any())).thenReturn(
                new MemberSignupResponse(1L, "runner01", "runner@runp.kr", OffsetDateTime.now())
        );

        mockMvc.perform(post("/api/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated());
        verify(memberService).signup(any());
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

    private static final String PASSWORD_BODY = """
            { "currentPassword": "runP@1234", "newPassword": "newPass@123" }
            """;

    @Test
    void 로그인한_회원이_비밀번호를_바꾸면_204_이고_토큰의_회원_id_로_바꾼다() throws Exception {
        when(jwtProvider.parseAccessToken("access-token")).thenReturn(7L);

        mockMvc.perform(patch("/api/members/me/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer access-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PASSWORD_BODY))
                .andExpect(status().isNoContent());
        verify(memberService).changePassword(eq(7L), any(PasswordChangeRequest.class));
    }

    @Test
    void 토큰_없이_비밀번호를_바꾸면_401() throws Exception {
        mockMvc.perform(patch("/api/members/me/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PASSWORD_BODY))
                .andExpect(status().isUnauthorized());
        verify(memberService, never()).changePassword(any(), any());
    }

    @Test
    void 새_비밀번호가_규칙에_맞지_않으면_400() throws Exception {
        when(jwtProvider.parseAccessToken("access-token")).thenReturn(7L);

        mockMvc.perform(patch("/api/members/me/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer access-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PASSWORD_BODY.replace("newPass@123", "short")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("새 비밀번호는")));
        verify(memberService, never()).changePassword(any(), any());
    }

    @Test
    void 현재_비밀번호가_틀리면_401_이_아니라_400과_메시지를_돌려준다() throws Exception {
        when(jwtProvider.parseAccessToken("access-token")).thenReturn(7L);
        doThrow(new BadRequestException("현재 비밀번호가 올바르지 않습니다."))
                .when(memberService).changePassword(eq(7L), any());

        mockMvc.perform(patch("/api/members/me/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer access-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PASSWORD_BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("현재 비밀번호가 올바르지 않습니다."));
    }

    private static final String WITHDRAW_BODY = """
            { "password": "runP@1234" }
            """;

    @Test
    void 로그인한_회원이_탈퇴하면_204_이고_토큰의_회원_id_로_탈퇴한다() throws Exception {
        when(jwtProvider.parseAccessToken("access-token")).thenReturn(7L);

        mockMvc.perform(delete("/api/members/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer access-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(WITHDRAW_BODY))
                .andExpect(status().isNoContent());
        verify(memberService).withdraw(eq(7L), any(MemberWithdrawRequest.class));
    }

    @Test
    void 토큰_없이_탈퇴하면_401() throws Exception {
        mockMvc.perform(delete("/api/members/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(WITHDRAW_BODY))
                .andExpect(status().isUnauthorized());
        verify(memberService, never()).withdraw(any(), any());
    }

    @Test
    void 비밀번호_없이_탈퇴하면_회원에_따라_서비스가_판단한다_비밀번호가_있는_회원은_400() throws Exception {
        // 소셜 가입 회원은 비밀번호가 없어서 빈 값도 받아 서비스로 넘긴다 (MemberService.withdraw)
        when(jwtProvider.parseAccessToken("access-token")).thenReturn(7L);
        doThrow(new BadRequestException("비밀번호를 입력해 주세요."))
                .when(memberService).withdraw(eq(7L), any());

        mockMvc.perform(delete("/api/members/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer access-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("비밀번호를 입력해 주세요."));
    }

    @Test
    void 탈퇴할_때_비밀번호가_틀리면_400과_메시지를_돌려준다() throws Exception {
        when(jwtProvider.parseAccessToken("access-token")).thenReturn(7L);
        doThrow(new BadRequestException("비밀번호가 올바르지 않습니다."))
                .when(memberService).withdraw(eq(7L), any());

        mockMvc.perform(delete("/api/members/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer access-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(WITHDRAW_BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("비밀번호가 올바르지 않습니다."));
    }
}
