package com.runb.api.modules.auth.controller;

import com.runb.api.config.SecurityConfig;
import com.runb.api.exception.ConflictException;
import com.runb.api.global.security.JwtProvider;
import com.runb.api.modules.auth.dto.EmailCodeSentResponse;
import com.runb.api.modules.auth.dto.SignupEmailVerifiedResponse;
import com.runb.api.modules.auth.service.SignupEmailService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 회원가입 전에 쓰는 API 라 로그인(Authorization 헤더) 없이 호출한다
@WebMvcTest(SignupEmailController.class)
@Import({SecurityConfig.class, JwtProvider.class})
@TestPropertySource(properties = {
        "jwt.secret=test-secret-for-signup-email-0123456789",
        "jwt.refresh-token-expiration=14d"
})
class SignupEmailControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SignupEmailService signupEmailService;

    @Test
    void 로그인_없이_인증번호를_받으면_200과_남은_시간을_돌려준다() throws Exception {
        when(signupEmailService.sendCode(any())).thenReturn(new EmailCodeSentResponse(300, 60));

        mockMvc.perform(post("/api/auth/signup-email/code")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"email\": \"runner@runp.kr\" }"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.expiresIn").value(300))
                .andExpect(jsonPath("$.data.resendAvailableIn").value(60));
    }

    @Test
    void 이메일_형식이_틀리면_400_이고_인증번호를_보내지_않는다() throws Exception {
        mockMvc.perform(post("/api/auth/signup-email/code")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"email\": \"not-an-email\" }"))
                .andExpect(status().isBadRequest());
        verify(signupEmailService, never()).sendCode(any());
    }

    @Test
    void 이미_가입된_이메일이면_409와_메시지를_돌려준다() throws Exception {
        when(signupEmailService.sendCode(any())).thenThrow(new ConflictException("이미 가입된 이메일입니다."));

        mockMvc.perform(post("/api/auth/signup-email/code")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"email\": \"runner@runp.kr\" }"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("이미 가입된 이메일입니다."));
    }

    @Test
    void 로그인_없이_인증번호를_확인하면_이메일_인증_토큰을_돌려준다() throws Exception {
        when(signupEmailService.verifyCode(any()))
                .thenReturn(SignupEmailVerifiedResponse.of("verified-token", Duration.ofMinutes(30)));

        mockMvc.perform(post("/api/auth/signup-email/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"email\": \"runner@runp.kr\", \"code\": \"123456\" }"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.emailVerificationToken").value("verified-token"))
                .andExpect(jsonPath("$.data.expiresIn").value(1800));
    }

    @Test
    void 인증번호가_6자리_숫자가_아니면_400() throws Exception {
        mockMvc.perform(post("/api/auth/signup-email/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"email\": \"runner@runp.kr\", \"code\": \"12ab\" }"))
                .andExpect(status().isBadRequest());
        verify(signupEmailService, never()).verifyCode(any());
    }
}
