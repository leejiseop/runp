package com.runb.api.modules.auth.controller;

import com.runb.api.config.SecurityConfig;
import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.TooManyRequestsException;
import com.runb.api.global.security.JwtProvider;
import com.runb.api.modules.auth.dto.EmailCodeSentResponse;
import com.runb.api.modules.auth.dto.EmailCodeVerifyRequest;
import com.runb.api.modules.auth.dto.FindLoginIdResponse;
import com.runb.api.modules.auth.dto.PasswordResetRequest;
import com.runb.api.modules.auth.dto.PasswordResetTokenResponse;
import com.runb.api.modules.auth.service.AccountRecoveryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 모두 로그인(Authorization 헤더) 없이 호출한다
// 형식 검사(@Valid) 오류 message 는 GlobalExceptionHandler 가 "Bad Request - " 를 앞에 붙인다
@WebMvcTest(AccountRecoveryController.class)
@Import({SecurityConfig.class, JwtProvider.class})
@TestPropertySource(properties = {
        "jwt.secret=test-secret-for-account-recovery-0123456789",
        "jwt.refresh-token-expiration=14d"
})
class AccountRecoveryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AccountRecoveryService accountRecoveryService;

    private static final String VERIFY_BODY = """
            { "email": "runner@runp.kr", "code": "123456" }
            """;

    // ---- 아이디 찾기 ----

    @Test
    void 아이디_찾기_인증번호를_받으면_200과_남은_시간을_돌려준다() throws Exception {
        when(accountRecoveryService.sendFindLoginIdCode(any())).thenReturn(new EmailCodeSentResponse(300, 60));

        mockMvc.perform(post("/api/auth/find-login-id/code")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "email": "runner@runp.kr" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.expiresIn").value(300))
                .andExpect(jsonPath("$.data.resendAvailableIn").value(60));
    }

    @Test
    void 이메일_형식이_틀리면_400_이고_인증번호를_보내지_않는다() throws Exception {
        mockMvc.perform(post("/api/auth/find-login-id/code")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "email": "not-an-email" }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bad Request - 이메일 형식이 올바르지 않습니다."));
        verify(accountRecoveryService, never()).sendFindLoginIdCode(any());
    }

    @Test
    void 너무_자주_받으면_429와_메시지를_돌려준다() throws Exception {
        when(accountRecoveryService.sendFindLoginIdCode(any()))
                .thenThrow(new TooManyRequestsException("인증번호는 1분에 한 번만 받을 수 있습니다. 잠시 후 다시 시도해 주세요."));

        mockMvc.perform(post("/api/auth/find-login-id/code")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "email": "runner@runp.kr" }
                                """))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value(429))
                .andExpect(jsonPath("$.message").value("인증번호는 1분에 한 번만 받을 수 있습니다. 잠시 후 다시 시도해 주세요."));
    }

    @Test
    void 인증번호가_맞으면_아이디를_돌려준다() throws Exception {
        when(accountRecoveryService.findLoginId(new EmailCodeVerifyRequest("runner@runp.kr", "123456")))
                .thenReturn(new FindLoginIdResponse("runner01"));

        mockMvc.perform(post("/api/auth/find-login-id")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VERIFY_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.loginId").value("runner01"));
    }

    @Test
    void 인증번호가_틀리면_401이_아니라_400() throws Exception {
        when(accountRecoveryService.findLoginId(any())).thenThrow(new BadRequestException("인증번호가 올바르지 않습니다."));

        mockMvc.perform(post("/api/auth/find-login-id")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VERIFY_BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("인증번호가 올바르지 않습니다."));
    }

    @Test
    void 인증번호가_6자리_숫자가_아니면_400() throws Exception {
        mockMvc.perform(post("/api/auth/find-login-id")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VERIFY_BODY.replace("123456", "12ab")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bad Request - 인증번호 6자리를 입력해 주세요."));
        verify(accountRecoveryService, never()).findLoginId(any());
    }

    // ---- 비밀번호 찾기 ----

    @Test
    void 비밀번호_찾기_인증번호를_받으려면_아이디가_필요하다() throws Exception {
        mockMvc.perform(post("/api/auth/password-reset/code")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "loginId": "", "email": "runner@runp.kr" }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bad Request - 아이디를 입력해 주세요."));
        verify(accountRecoveryService, never()).sendPasswordResetCode(any());
    }

    @Test
    void 비밀번호_찾기_인증번호가_맞으면_재설정_토큰을_돌려준다() throws Exception {
        when(accountRecoveryService.verifyPasswordResetCode(any()))
                .thenReturn(new PasswordResetTokenResponse("reset-token", 600));

        mockMvc.perform(post("/api/auth/password-reset/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VERIFY_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.resetToken").value("reset-token"))
                .andExpect(jsonPath("$.data.expiresIn").value(600));
    }

    @Test
    void 새_비밀번호를_저장하면_204() throws Exception {
        mockMvc.perform(post("/api/auth/password-reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "resetToken": "reset-token", "newPassword": "newRunP@5678" }
                                """))
                .andExpect(status().isNoContent());
        verify(accountRecoveryService).resetPassword(new PasswordResetRequest("reset-token", "newRunP@5678"));
    }

    @Test
    void 새_비밀번호가_규칙에_맞지_않으면_400_이고_재설정_토큰을_쓰지_않는다() throws Exception {
        mockMvc.perform(post("/api/auth/password-reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "resetToken": "reset-token", "newPassword": "short" }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bad Request - 새 비밀번호는 영문, 숫자, 특수문자를 모두 포함해 8~64자여야 합니다."));
        verify(accountRecoveryService, never()).resetPassword(any());
    }
}
